# 视频模块 API 文档（MVP v0.2）

> 范围：跑通「投稿 → 看视频」。
> 前置：用户模块的 `/users/me`、`/users/{id}` 已完成；本模块新增 `bilibili-video`。
> v0.2：文件存储由本地磁盘改为**阿里云 OSS**；建表脚本独立到 `sql/video.sql`。
> 文档状态：待实现。

## 目录

- [0. 接口范围](#0-接口范围)
- [1. 通用约定](#1-通用约定)
- [2. 分区列表](#2-分区列表)
- [3. OSS 文件上传](#3-oss-文件上传)
- [4. 投稿](#4-投稿)
- [5. 视频列表](#5-视频列表)
- [6. 视频详情](#6-视频详情)
- [7. 流程串联](#7-流程串联)
- [8. 实现清单](#8-实现清单)
- [9. 这一轮明确不做](#9-这一轮明确不做)
- [10. 后续文档](#10-后续文档)

---

## 0. 接口范围

| 方法 | 路径 | 需要登录 | 说明 |
| --- | --- | --- | --- |
| GET | `/categories` | 是 | 分区树，投稿选分区、首页 Tab |
| POST | `/upload?type=cover` | 是 | 上传封面到 OSS |
| POST | `/upload?type=video` | 是 | 上传视频到 OSS |
| POST | `/videos` | 是 | 投稿 |
| GET | `/videos` | 是 | 视频列表（首页 / 分区 / 某个用户） |
| GET | `/videos/{id}` | 是 | 视频详情 + 播放量 +1 |

**为什么是这 6 个：**

- 投稿需要先拿到分区、上传封面和视频，再提交元数据；
- 看视频需要列表和详情；
- 作者信息从 `user` 表批量查，不走 HTTP 调用户模块；
- 弹幕、评论、点赞投币是后续模块，本模块只预留计数字段（`danmaku_count`、`comment_count` 等），不实现对应接口。

**模块依赖：**

```
bilibili-web
  └── bilibili-video
        ├── bilibili-framework
        ├── bilibili-user      # 复用 UserMapper、UserVO、UserBriefVO
        └── aliyun-sdk-oss     # OSS 上传
```

---

## 1. 通用约定

基础约定（响应体、认证头、错误码）与 [用户模块 API 文档](./user-api.md) 一致，这里只列差异。

### 1.1 响应体

```json
{
  "code": 0,
  "message": "ok",
  "data": {},
  "timestamp": 1764590000000
}
```

### 1.2 分页响应

列表接口统一返回 `PageVO<T>`：

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "records": [],
    "total": 42,
    "page": 1,
    "size": 10,
    "pages": 5
  },
  "timestamp": 1764590000000
}
```

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| records | array | 当前页数据 |
| total | long | 总条数 |
| page | long | 当前页码，从 1 开始 |
| size | long | 每页条数 |
| pages | long | 总页数，`(total + size - 1) / size` |

### 1.3 新增错误码

在 `ResultCode` 用户域之后追加视频域：

| code | HTTP | message | 场景 |
| --- | --- | --- | --- |
| 20001 | 404 | 分区不存在或不可用 | `categoryId` 查不到、已停用、或不是叶子分区 |
| 20002 | 404 | 视频不存在 | id 查不到、已删除、未发布 |

通用错误码沿用：40000 参数不合法、40002 参数类型错误、40100 未登录、41300 上传过大、41500 文件类型不支持、50000 服务端异常。

### 1.4 ID、时间、URL

- **视频 ID、用户 ID（雪花）用字符串**；**分区 ID 用小整数，用 number**。
- 时间格式 `yyyy-MM-dd HH:mm:ss`。
- 上传接口返回 **OSS 绝对 URL**，例如：
  `https://bilibili-demo.oss-cn-hangzhou.aliyuncs.com/bilibili/cover/2026/12/03/xxx.jpg`
- 数据库 `cover_url` / `video_url` 直接存这个 URL，长度按 512 预留。

---

## 2. 分区列表

`GET /categories`　需要登录
category
用于：投稿页选择分区、首页分区 Tab。

**请求参数**：无

**成功响应** `200`

```json
{
  "code": 0,
  "message": "ok",
  "data": [
    {
      "id": 1,
      "name": "动画",
      "children": [
        { "id": 11, "name": "MAD·AMV", "children": [] },
        { "id": 12, "name": "MMD·3D", "children": [] }
      ]
    },
    {
      "id": 4,
      "name": "游戏",
      "children": [
        { "id": 41, "name": "单机游戏", "children": [] },
        { "id": 42, "name": "电子竞技", "children": [] }
      ]
    }
  ],
  "timestamp": 1764590000000
}
```

**字段说明（`CategoryVO`）**

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | int | 分区 ID |
| name | string | 分区名 |
| children | array | 子分区，叶子节点为空数组 |

**规则**

- 只返回 `status = 1` 的分区，按 `sort` 升序；
- 两级结构，父分区 `parent_id = 0`；
- 投稿只能选**叶子分区**。

**失败**：401 / 40100、500 / 50000。

---

## 3. OSS 文件上传

`POST /upload?type=cover`　或　`POST /upload?type=video`　需要登录

用于：投稿前上传封面和视频文件。文件由服务端上传到阿里云 OSS，返回可直接访问的 URL。

**Query 参数**

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| type | string | 是 | `cover` 或 `video` |

**Form-data**

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| file | file | 是 | 文件本体 |

**限制**

| type | 大小上限 | 允许的扩展名 |
| --- | --- | --- |
| cover | 5 MB | jpg / jpeg / png / webp |
| video | 500 MB | mp4 / webm |

**成功响应** `200`

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "url": "https://bilibili-demo.oss-cn-hangzhou.aliyuncs.com/bilibili/cover/2026/12/03/0f8f6c2e-8a1b-4c3d-9e7f-2b1a0c9d8e7f.jpg",
    "objectKey": "bilibili/cover/2026/12/03/0f8f6c2e-8a1b-4c3d-9e7f-2b1a0c9d8e7f.jpg",
    "originalName": "cover.jpg",
    "size": 234567,
    "contentType": "image/jpeg"
  },
  "timestamp": 1764590000000
}
```

**失败**

| HTTP | code | 场景 |
| --- | --- | --- |
| 400 | 40000 | 没有文件、type 不合法、文件名为空 |
| 401 | 40100 | 未登录 |
| 413 | 41300 | 超过大小限制 |
| 415 | 41500 | 扩展名或 Content-Type 不在白名单 |
| 500 | 50000 | OSS 上传失败、OSS 配置缺失 |

**实现规则**

- 服务端用阿里云 OSS SDK 上传（`com.aliyun.oss:aliyun-sdk-oss`），**不落本地磁盘**；
- object key 结构：`{oss.dir-prefix}/{type}/{yyyy}/{MM}/{dd}/{uuid}.{ext}`；
  例如 `bilibili/video/2026/12/03/6f1c2b9e-8a1b-4c3d-9e7f-2b1a0c9d8e7f.mp4`；
- 文件名用 UUID，**不要使用原始文件名**，避免重名和路径注入；
- 扩展名统一转小写后校验，同时校验 Content-Type；校验通过后再上传；
- 上传前先检查大小和类型，不要把非法文件传到 OSS；
- 返回的 `url = {oss.public-domain}/{objectKey}`，`public-domain` 末尾不要带 `/`；
- Bucket 使用**公共读**（demo 简化）；生产建议私有读 + 签名 URL，或走 CDN；
- AccessKey 只从环境变量读取，禁止提交到仓库；
- 视频体积大，后续可以改成 OSS 预签名直传，避免占用应用服务器带宽。

---

## 4. 投稿

`POST /videos`　需要登录

**请求体**

| 字段 | 类型 | 必填 | 约束 | 说明 |
| --- | --- | --- | --- | --- |
| title | string | 是 | 1-80 字 | 标题 |
| videoUrl | string | 是 | 1-512，必须是 OSS 地址 | 上传接口返回的视频 URL |
| coverUrl | string | 是 | 1-512，必须是 OSS 地址 | 上传接口返回的封面 URL |
| description | string | 否 | ≤ 2000 字 | 简介，默认空串 |
| categoryId | int | 是 | 必须是启用的叶子分区 | 分区 |
| duration | int | 是 | 1-86400 | 时长（秒），客户端提供 |

**请求示例**

```json
{
  "title": "【MAD】用 3 分钟看完这部番",
  "videoUrl": "https://bilibili-demo.oss-cn-hangzhou.aliyuncs.com/bilibili/video/2026/12/03/6f1c2b9e-....mp4",
  "coverUrl": "https://bilibili-demo.oss-cn-hangzhou.aliyuncs.com/bilibili/cover/2026/12/03/0f8f6c2e-....jpg",
  "description": "第一次投稿，欢迎三连。",
  "categoryId": 11,
  "duration": 183
}
```

**成功响应** `200`

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "id": "1950123456789012345"
  },
  "timestamp": 1764590000000
}
```

**失败**

| HTTP | code | 场景 |
| --- | --- | --- |
| 400 | 40000 | 参数校验失败；URL 不属于当前 OSS 域名 |
| 401 | 40100 | 未登录 |
| 404 | 20001 | 分区不存在、已停用、或选了父分区 |
| 500 | 50000 | 服务端异常 |

**业务规则**

- `userId` 从 token 取 `StpUtil.getLoginIdAsLong()`，不接受前端传；
- `coverUrl` / `videoUrl` 必须以配置的 `oss.public-domain` 开头，防止提交任意外链；
- 新稿件直接 `status = 1`（已发布），不做审核；
- 各项计数初始化为 0；
- `create_time` 即发布时间；
- `duration` 目前信任客户端，后续接 FFmpeg 探测再改。

---

## 5. 视频列表

`GET /videos`　需要登录

用于：首页推荐流、分区页、某个用户的投稿列表。

**Query 参数**

| 参数 | 类型 | 必填 | 默认 | 说明 |
| --- | --- | --- | --- | --- |
| page | int | 否 | 1 | 页码，≥ 1 |
| size | int | 否 | 10 | 每页条数，1-50 |
| categoryId | int | 否 | - | 按分区过滤 |
| userId | long | 否 | - | 按作者过滤 |
| sort | string | 否 | new | `new` 最新 / `hot` 最热 |

**成功响应** `200`

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "records": [
      {
        "id": "1950123456789012345",
        "title": "【MAD】用 3 分钟看完这部番",
        "coverUrl": "https://bilibili-demo.oss-cn-hangzhou.aliyuncs.com/bilibili/cover/2026/12/03/0f8f6c2e-....jpg",
        "duration": 183,
        "playCount": 1024,
        "danmakuCount": 32,
        "createTime": "2026-12-01 20:30:00",
        "author": {
          "id": "1900534264412372993",
          "nickname": "星野アキラ",
          "avatar": "https://api.dicebear.com/7.x/adventurer/png?seed=akira0721"
        }
      }
    ],
    "total": 1,
    "page": 1,
    "size": 10,
    "pages": 1
  },
  "timestamp": 1764590000000
}
```

**字段说明（`VideoCardVO`）**

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | string | 视频 ID |
| title | string | 标题 |
| coverUrl | string | OSS 封面 URL |
| duration | int | 时长（秒） |
| playCount | int | 播放量 |
| danmakuCount | int | 弹幕数 |
| createTime | string | 投稿时间 |
| author | object | `UserBriefVO`：`id`、`nickname`、`avatar` |

**规则**

- 只查 `status = 1 and deleted = 0`；（查询已经发布的和未删除的）
- `new`：`create_time desc, id desc`；`hot`：`play_count desc, create_time desc`；
- `categoryId` 只做精确匹配，父分区不自动包含子分区（MVP）；
- `userId` 查不到用户时返回空列表，不返回 404；
- 先分页查 `video`，再按 `user_id` 批量查 `user`，在内存里组装 `author`，避免 N+1。

**失败**

| HTTP | code | 场景 |
| --- | --- | --- |
| 400 | 40000 | size 超限、sort 非法 |
| 400 | 40002 | page/categoryId/userId 类型错误 |
| 401 | 40100 | 未登录 |

---

## 6. 视频详情

`GET /videos/{id}`　需要登录

**路径参数**

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | long | 是 | 视频 ID |

**成功响应** `200`

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "id": "1950123456789012345",
    "title": "【MAD】用 3 分钟看完这部番",
    "coverUrl": "https://bilibili-demo.oss-cn-hangzhou.aliyuncs.com/bilibili/cover/2026/12/03/0f8f6c2e-....jpg",
    "videoUrl": "https://bilibili-demo.oss-cn-hangzhou.aliyuncs.com/bilibili/video/2026/12/03/6f1c2b9e-....mp4",
    "description": "第一次投稿，欢迎三连。",
    "duration": 183,
    "categoryId": 11,
    "categoryName": "MAD·AMV",
    "playCount": 1025,
    "danmakuCount": 32,
    "commentCount": 8,
    "likeCount": 120,
    "coinCount": 30,
    "favoriteCount": 45,
    "createTime": "2026-12-01 20:30:00",
    "author": {
      "id": "1900534264412372993",
      "nickname": "星野アキラ",
      "avatar": "https://api.dicebear.com/7.x/adventurer/png?seed=akira0721",
      "signature": "二次元浓度超标，喜欢深夜追番。",
      "gender": 2,
      "level": 6,
      "createTime": "2025-03-14 21:07:33"
    }
  },
  "timestamp": 1764590000000
}
```

**字段说明（`VideoDetailVO`）**

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | string | 视频 ID |
| title | string | 标题 |
| coverUrl | string | OSS 封面 URL |
| videoUrl | string | OSS 视频 URL，给 `<video>` 播放 |
| description | string | 简介 |
| duration | int | 时长（秒） |
| categoryId | int | 分区 ID |
| categoryName | string | 分区名 |
| playCount | int | 播放量（本次已 +1） |
| danmakuCount | int | 弹幕数 |
| commentCount | int | 评论数 |
| likeCount | int | 点赞数 |
| coinCount | int | 投币数 |
| favoriteCount | int | 收藏数 |
| createTime | string | 投稿时间 |
| author | object | `UserVO`，完整公开资料 |

**规则**

- 只允许查看 `status = 1` 的视频，其他一律 20002；
- 每次请求 `play_count = play_count + 1`，再查详情返回（返回值已包含本次 +1）；
- `author` 用 `userMapper.selectById(video.getUserId())`，用户被删时返回 `null` 或降级为「已注销用户」；
- 后续互动模块再补充 `liked` / `coined` / `favorited` 字段。

**失败**

| HTTP | code | 场景 |
| --- | --- | --- |
| 400 | 40002 | id 不是数字 |
| 401 | 40100 | 未登录 |
| 404 | 20002 | 视频不存在、已删除、未发布 |
| 500 | 50000 | 服务端异常 |

---

## 7. 流程串联

```bash
BASE=http://localhost:8080
TOKEN=<登录后拿到的 token>

# 1. 分区
curl -s "$BASE/categories" -H "satoken: $TOKEN"

# 2. 上传封面（返回 OSS URL）
curl -s -X POST "$BASE/upload?type=cover" \
  -H "satoken: $TOKEN" \
  -F "file=@cover.jpg"

# 3. 上传视频（返回 OSS URL）
curl -s -X POST "$BASE/upload?type=video" \
  -H "satoken: $TOKEN" \
  -F "file=@demo.mp4"

# 4. 投稿（把上一步返回的 url 填进来）
curl -s -X POST "$BASE/videos" \
  -H "satoken: $TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{
    "title": "【MAD】用 3 分钟看完这部番",
    "videoUrl": "https://bilibili-demo.oss-cn-hangzhou.aliyuncs.com/bilibili/video/2026/12/03/6f1c2b9e-....mp4",
    "coverUrl": "https://bilibili-demo.oss-cn-hangzhou.aliyuncs.com/bilibili/cover/2026/12/03/0f8f6c2e-....jpg",
    "description": "第一次投稿，欢迎三连。",
    "categoryId": 11,
    "duration": 183
  }'

# 5. 列表
curl -s "$BASE/videos?page=1&size=10&sort=new" -H "satoken: $TOKEN"

# 6. 详情
curl -s "$BASE/videos/1950123456789012345" -H "satoken: $TOKEN"
```

**验收顺序：**

1. `/categories` 返回两级树；
2. 两个上传接口返回 OSS URL，浏览器直接访问该 URL 能看到图片 / 能播放视频（Bucket 公共读或 URL 带签名）；
3. 投稿成功，返回视频 id；
4. 列表能看到刚投稿的视频，作者信息正确；
5. 详情能播放，`playCount` 每次刷新 +1；
6. 访问不存在的 id 返回 404 / 20002。

---

## 8. 实现清单

### 8.1 新建模块

1. 父 `pom.xml` 的 `<modules>` 加 `bilibili-video`，`dependencyManagement` 加对应坐标；
2. `bilibili-video/pom.xml` 依赖 `bilibili-framework`、`bilibili-user`、`com.aliyun.oss:aliyun-sdk-oss`（版本在父 pom 的 `dependencyManagement` 固定，如 `3.17.4`）；
3. `bilibili-web/pom.xml` 依赖 `bilibili-video`（传递依赖会带上 user/framework）。

### 8.2 表结构

完整可执行脚本：[`sql/video.sql`](../sql/video.sql)，包含建库、`category`、`video` 和分区种子数据。

```bash
mysql -uroot -p < sql/video.sql
```

```sql
CREATE TABLE `category` (
  `id`        INT         NOT NULL,
  `parent_id` INT         NOT NULL DEFAULT 0,
  `name`      VARCHAR(32) NOT NULL,
  `sort`      INT         NOT NULL DEFAULT 0,
  `status`    TINYINT     NOT NULL DEFAULT 1 COMMENT '0停用 1启用',
  PRIMARY KEY (`id`),
  KEY `idx_parent` (`parent_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='分区';

CREATE TABLE `video` (
  `id`             BIGINT UNSIGNED NOT NULL COMMENT '视频ID',
  `user_id`        BIGINT UNSIGNED NOT NULL COMMENT '投稿人ID',
  `category_id`    INT             NOT NULL COMMENT '分区ID',
  `title`          VARCHAR(80)     NOT NULL,
  `cover_url`      VARCHAR(512)    NOT NULL DEFAULT '' COMMENT 'OSS封面URL',
  `video_url`      VARCHAR(512)    NOT NULL COMMENT 'OSS视频URL',
  `description`    VARCHAR(2000)   NOT NULL DEFAULT '',
  `duration`       INT             NOT NULL DEFAULT 0 COMMENT '时长（秒）',
  `play_count`     INT             NOT NULL DEFAULT 0,
  `danmaku_count`  INT             NOT NULL DEFAULT 0,
  `comment_count`  INT             NOT NULL DEFAULT 0,
  `like_count`     INT             NOT NULL DEFAULT 0,
  `coin_count`     INT             NOT NULL DEFAULT 0,
  `favorite_count` INT             NOT NULL DEFAULT 0,
  `status`         TINYINT         NOT NULL DEFAULT 1 COMMENT '0待审核 1已发布 2已下架',
  `create_time`    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `update_time`    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  `deleted`        TINYINT         NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_status_create` (`status`, `create_time`),
  KEY `idx_status_play` (`status`, `play_count`),
  KEY `idx_user_status_create` (`user_id`, `status`, `create_time`),
  KEY `idx_category_status_create` (`category_id`, `status`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='视频';
```

分区种子数据（`sql/video.sql` 里已包含，可重复执行）：

```sql
INSERT INTO `category` (`id`, `parent_id`, `name`, `sort`, `status`) VALUES
(1, 0, '动画', 1, 1),
(11, 1, 'MAD·AMV', 1, 1),
(12, 1, 'MMD·3D', 2, 1),
(4, 0, '游戏', 2, 1),
(41, 4, '单机游戏', 1, 1),
(42, 4, '电子竞技', 2, 1)
ON DUPLICATE KEY UPDATE
  `parent_id` = VALUES(`parent_id`),
  `name` = VALUES(`name`),
  `sort` = VALUES(`sort`),
  `status` = VALUES(`status`);
```

### 8.3 OSS 配置与关键实现

`application-dev.yaml`（生产用环境变量注入）：

```yaml
oss:
  endpoint: oss-cn-hangzhou.aliyuncs.com
  access-key-id: ${OSS_ACCESS_KEY_ID:}
  access-key-secret: ${OSS_ACCESS_KEY_SECRET:}
  bucket: bilibili-demo
  public-domain: https://bilibili-demo.oss-cn-hangzhou.aliyuncs.com
  dir-prefix: bilibili
```

| 事项 | 做法 |
| --- | --- |
| OSS 客户端 | `OSSClient` 做成单例 Bean，`@Bean(destroyMethod = "shutdown")`；设置连接超时、读写超时、最大连接数 |
| 配置类 | `OssProperties`（`@ConfigurationProperties(prefix = "oss")`）+ `OssConfig` 创建 `OSSClient` |
| object key | `{dir-prefix}/{type}/{yyyy}/{MM}/{dd}/{uuid}.{ext}`，UUID 文件名 |
| 上传校验 | 扩展名 + Content-Type 白名单、大小限制；校验通过后再 `putObject` |
| 元数据 | `ObjectMetadata` 设置 `contentType`、`contentLength` |
| URL 生成 | `public-domain` + `/` + objectKey，拼接前去掉尾部斜杠 |
| URL 校验 | 投稿时要求 `coverUrl` / `videoUrl` 以 `oss.public-domain` 开头 |
| 上传限制 | `spring.servlet.multipart.max-file-size: 500MB`、`max-request-size: 520MB` |
| 分页 | 注册 `MybatisPlusInterceptor` + `PaginationInnerInterceptor(DbType.MYSQL)`，否则 `selectPage` 不带 LIMIT |
| 播放量 +1 | `LambdaUpdateWrapper.setSql("play_count = play_count + 1")`，再查询返回 |
| 作者信息 | 列表：按 `user_id` 去重后 `selectBatchIds`；详情：`selectById` |
| 分区校验 | 投稿时查 `category`，要求 `status=1 and parent_id<>0` |
| Bucket 权限 | demo 用公共读；生产改私有读 + 签名 URL / CDN |
| 密钥管理 | AK/SK 只从环境变量读，禁止入库、禁止写进配置文件 |

**OSS 准备步骤：**

1. 创建 Bucket（例如 `bilibili-demo`），读写权限设为公共读；
2. 创建 RAM 子账号，只授予 `oss:PutObject`，资源范围 `acs:oss:*:*:bilibili-demo/bilibili/*`；
3. 生成 AccessKey，配置到环境变量 `OSS_ACCESS_KEY_ID` / `OSS_ACCESS_KEY_SECRET`；
4. 如果前端跨域直接读取 OSS，给 Bucket 配 CORS；普通 `<video>` 播放一般不需要。

### 8.4 新增公共类

- `bilibili-common`：`PageVO<T>`；`ResultCode` 加 `CATEGORY_NOT_FOUND(20001)`、`VIDEO_NOT_FOUND(20002)`；
- `bilibili-user`：`UserBriefVO`（`id`、`nickname`、`avatar`），视频卡片、评论、弹幕共用；
- `bilibili-video`：`CategoryEntity`、`VideoEntity`、`CategoryMapper`、`VideoMapper`、`CategoryService`、`VideoService`、`OssProperties`、`OssConfig`、`OssStorageService`、`VideoController`、`CategoryController`、`UploadController`、`PublishVideoDTO`、`VideoCardVO`、`VideoDetailVO`、`CategoryVO`、`UploadVO`。

### 8.5 开始前必须先修的两件事

1. **`GlobalExceptionHandler` 补 `BusinessException`**：现在抛 `BusinessException(USER_NOT_FOUND)` 会变成 500，本模块的 20001 / 20002 也出不来；
2. **注册分页插件**：没有 `PaginationInnerInterceptor`，`selectPage` 会查全表且 `total=0`。

---

## 9. 这一轮明确不做

- 视频转码、自动截封面、时长服务端探测
- 审核流（直接发布）
- 标签、分区多选、父分区聚合查询
- 编辑 / 删除稿件
- 搜索、推荐、排行榜
- 分片上传、断点续传、预签名直传
- 私有 Bucket、签名 URL、CDN 加速
- 播放进度、观看历史
- 点赞、投币、收藏、弹幕、评论（下一轮）

---

## 10. 后续文档

按流程顺序：

1. `docs/danmaku-api.md`：拉取弹幕、发送弹幕
2. `docs/comment-api.md`：评论列表、发表评论、回复
3. `docs/interaction-api.md`：点赞、投币、收藏、三连，以及用户余额扣减
