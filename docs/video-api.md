# 视频模块 API 文档（`bilibili-video`）

> 实现状态：**已实现**
> 职责：分区、视频、文件上传
> 公共约定（响应体、鉴权、错误码、ID 与时间）见 [README.md](./README.md)，本文档只写模块差异。

## 目录

- [0. 接口清单](#0-接口清单)
- [1. 分区](#1-分区)
- [2. 文件上传](#2-文件上传)
- [3. 视频](#3-视频)
- [4. 数据表](#4-数据表)
- [5. 待确认](#5-待确认)

---

## 0. 接口清单

| 职责 | 方法 | 路径 | 鉴权 | 说明 |
| --- | --- | --- | --- | --- |
| 分区 | GET | `/categories` | 是 | 两级分区树 |
| 文件上传 | POST | `/upload?type=cover` | 是 | 上传封面到 OSS |
| 文件上传 | POST | `/upload?type=video` | 是 | 上传视频到 OSS |
| 视频 | POST | `/videos` | 是 | 投稿 |
| 视频 | GET | `/videos` | 是 | 视频列表（分页） |
| 视频 | GET | `/videos/{id}` | 是 | 视频详情，播放量 +1 |

**Controller 映射方式**：`VideoController` 与 `UploadController` 均**没有类级 `@RequestMapping`**，路径直接写在方法上。

---

## 1. 分区

### 获取分区树

`GET /categories`　需要登录

**用途**：投稿页选择分区、首页分区 Tab。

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
  "timestamp": 1796725404819
}
```

**响应字段（`categoryVO`）**

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | int | 分区 ID（人工指定的小整数，**不是**雪花 ID，用 number） |
| name | string | 分区名 |
| children | array | 子分区数组，**叶子节点为空数组 `[]`，不会是 `null`** |

**实现行为**

- 只查 `status = 1` 的分区；
- 排序：`sort asc, id asc`；
- 两级结构，`parent_id = 0` 为根；
- 父分区不存在或已停用（数据异常）的子分区会被**跳过并记 warn 日志**，不影响其他分区；
- 无分区数据时返回空数组 `[]`。

**错误**

| HTTP | code | message | 场景 |
| --- | --- | --- | --- |
| 401 | 40100 | 请先登录 | 未登录 |
| 500 | 50000 | 服务器开小差了，请稍后再试 | 服务端异常 |

---

## 2. 文件上传

### 上传文件

`POST /upload?type=cover`　或　`POST /upload?type=video`　需要登录

**用途**：投稿前上传封面和视频文件。文件由服务端直传阿里云 OSS，**不落本地磁盘**。

**Query 参数**

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| type | string | 是 | 只能是 `cover` 或 `video` |

**Form-data 参数**

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| file | file | 是 | 文件本体 |

**type 对应的校验规则**（来自 `UploadServiceImpl.RULES`）

| type | 大小上限 | 允许的扩展名 | 允许的 Content-Type | 错误提示用名 |
| --- | --- | --- | --- | --- |
| cover | 5 MB | `jpg` `jpeg` `png` `webp` | `image/jpeg` `image/png` `image/webp` | 封面 |
| video | 500 MB | `mp4` `webm` | `video/mp4` `video/webm` | 视频 |

**请求示例**

```bash
curl -X POST "http://localhost:8080/upload?type=cover" \
  -H "satoken: <token>" \
  -F "file=@cover.png"
```

**成功响应** `200`

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "url": "https://java--9527.oss-cn-beijing.aliyuncs.com/bilibili/cover/2026/12/08/29328ecb007d4da79884f947c2ec88e3.png",
    "objectKey": "bilibili/cover/2026/12/08/29328ecb007d4da79884f947c2ec88e3.png",
    "originalName": "a.png",
    "size": 350,
    "contentType": "image/png"
  },
  "timestamp": 1796725416784
}
```

**响应字段（`UploadVO`）**

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| url | string | 可直接访问的完整 URL，= `public-domain` + `/` + `objectKey` |
| objectKey | string | OSS 对象 key |
| originalName | string | 原始文件名 |
| size | long | 文件大小（字节） |
| contentType | string | 最终使用的 Content-Type（可能是按扩展名兜底推断的） |

**objectKey 结构**

```
{dir-prefix}/{type}/{yyyy}/{MM}/{dd}/{uuid32}.{ext}
```

- `dir-prefix` 来自配置 `aliyun.oss.dir-prefix`，未配置时默认 `bilibili`；
- 日期取服务端当前日期；
- 文件名为 32 位无横线 UUID，**不使用原始文件名**；
- 扩展名统一转小写。

**校验顺序**（全部在本地完成，通过后才上传）

1. `type` 必须是 `cover` / `video`
2. 文件存在且非空
3. 原始文件名非空
4. 文件大小不超过该 type 上限
5. 扩展名在白名单内
6. Content-Type 在白名单内
7. OSS 配置完整（endpoint / access-key-id / access-key-secret / bucket / public-domain）

**Content-Type 兜底规则**：客户端未传 Content-Type，或传的是 `application/octet-stream`（通用二进制类型，curl 等工具常见）时，按扩展名推断真实类型再校验。其余情况按客户端声明的值校验。

**错误**

| HTTP | code | message | 场景 |
| --- | --- | --- | --- |
| 400 | 40001 | 缺少必要参数：type | 未传 `type` |
| 400 | 40000 | 没有文件，请用 form-data 上传 file 字段 | 未传 `file`，或不是 multipart 请求 |
| 400 | 40000 | 没有文件 | 传了 `file` 但内容为空 |
| 400 | 40000 | type 只能是 cover 或 video | `type` 取值非法 |
| 400 | 40000 | 文件名为空 | 原始文件名为空 |
| 413 | 41300 | 封面不能超过 5 MB / 视频不能超过 500 MB | 超过大小上限 |
| 413 | 41300 | 上传内容过大 | 超过 Spring multipart 上限 |
| 415 | 41500 | 不支持的扩展名：xxx，允许 [...] | 扩展名不在白名单 |
| 415 | 41500 | 不支持的 Content-Type：xxx | Content-Type 不在白名单 |
| 401 | 40100 | 请先登录 | 未登录 |
| 500 | 50000 | OSS 配置缺失，请检查 aliyun.oss.endpoint / access-key-id / access-key-secret / bucket / public-domain | 配置缺项 |
| 500 | 50000 | 文件读取失败，请重试 | 读取上传流时 IOException |
| 500 | 50000 | 文件上传失败，请稍后再试 | OSS SDK 抛异常 |

**上传大小限制的两层配置**

- Spring 层（`application.yaml`）：`max-file-size: 500MB`、`max-request-size: 510MB`；
- 业务层（`UploadServiceImpl`）：cover 5MB、video 500MB。

Spring 层超限由 `MaxUploadSizeExceededException` 处理，返回通用提示；业务层超限返回带具体上限的提示。

---

## 3. 视频

### 投稿

`POST /videos`　需要登录

**用途**：提交新稿件。

**请求体（`VideoCreateDTO`）**

| 字段 | 类型 | 必填 | 校验规则 | 说明 |
| --- | --- | --- | --- | --- |
| title | string | 是 | `@NotBlank`，`@Size(1, 80)` | 标题 |
| videoUrl | string | 是 | `@NotBlank`，`@Size(max=512)`，且必须以 OSS 域名开头 | 上传接口返回的视频 URL |
| coverUrl | string | 是 | `@NotBlank`，`@Size(max=512)`，且必须以 OSS 域名开头 | 上传接口返回的封面 URL |
| description | string | 否 | `@Size(max=2000)` | 简介，为 `null` 时后端存空串 |
| categoryId | int | 是 | `@NotNull`，且必须是**启用状态的叶子分区** | 分区 |
| duration | int | 是 | `@NotNull`，`@Min(1)`，`@Max(86400)` | 时长（秒） |

**请求示例**

```json
{
  "title": "文档验证视频",
  "videoUrl": "https://java--9527.oss-cn-beijing.aliyuncs.com/bilibili/video/2026/12/08/9894628bae874c74ae615c703c7c3234.mp4",
  "coverUrl": "https://java--9527.oss-cn-beijing.aliyuncs.com/bilibili/cover/2026/12/08/c9904690811b413681d3af8372f6b93f.png",
  "description": "用于文档验证",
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
    "id": "2130246956461588482"
  },
  "timestamp": 1796725427168
}
```

**响应字段（`VideoIdVO`）**

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | string | 新视频 ID（雪花，序列化为字符串） |

**业务规则**

- `userId` 从 token 取 `StpUtil.getLoginIdAsLong()`，**不接受前端传**；
- `categoryId` 必须存在、`status = 1`、且**没有子分区**（只能选叶子）；
- `coverUrl` / `videoUrl` 必须以配置的 `aliyun.oss.public-domain` 开头，防止提交任意外链；
- 新稿件 `status` 直接置为 `1`（已发布），**不做审核**；
- `playCount`、`danmakuCount`、`commentCount`、`likeCount`、`coinCount`、`favoriteCount` 全部初始化为 `0`；
- `createTime`、`updateTime` 由 MyBatis-Plus 自动填充。

**错误**

| HTTP | code | message | 场景 |
| --- | --- | --- | --- |
| 400 | 40000 | 标题不能为空 / 标题长度需在 1-80 字之间 | title 校验失败 |
| 400 | 40000 | 视频地址不能为空 / 视频地址最长 512 位 | videoUrl 校验失败 |
| 400 | 40000 | 封面地址不能为空 / 封面地址最长 512 位 | coverUrl 校验失败 |
| 400 | 40000 | 简介最长 2000 字 | description 超长 |
| 400 | 40000 | 请选择分区 | categoryId 为 null |
| 400 | 40000 | 时长不能为空 / 时长最小为 1 秒 / 时长最大为 86400 秒 | duration 校验失败 |
| 400 | 40000 | 封面地址必须是本站 OSS 上传返回的地址 | coverUrl 非本站 OSS 域名 |
| 400 | 40000 | 视频地址必须是本站 OSS 上传返回的地址 | videoUrl 非本站 OSS 域名 |
| 400 | 40003 | 请求体格式错误 | JSON 语法错误 |
| 401 | 40100 | 请先登录 | 未登录 |
| 404 | 20001 | 分区不存在或已停用 | categoryId 查不到或 `status != 1` |
| 404 | 20001 | 只能选择子分区 | categoryId 指向一级分区（有子分区） |
| 500 | 50000 | 服务器开小差了，请稍后再试 | 服务端异常 |

> **注意**：分区相关的两种失败都返回 **HTTP 404 + code 20001**，`message` 不同，前端需按 `message` 区分。

### 视频列表

`GET /videos`　需要登录

**用途**：首页推荐流、分区页、某个用户的投稿列表。

**Query 参数（`VideoListDTO`）**

| 参数 | 类型 | 必填 | 默认 | 校验规则 | 说明 |
| --- | --- | --- | --- | --- | --- |
| page | long | 否 | 1 | `@Min(1)` | 页码 |
| size | long | 否 | 10 | `@Min(1)` `@Max(50)` | 每页条数 |
| categoryId | int | 否 | - | 无 | 按分区精确过滤 |
| userId | long | 否 | - | 无 | 按作者过滤 |
| sort | string | 否 | `new` | `@Pattern("new\|hot")` | `new` 最新 / `hot` 最热 |

**成功响应** `200`

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "records": [
      {
        "id": "2130246956461588482",
        "title": "文档验证视频",
        "coverUrl": "https://java--9527.oss-cn-beijing.aliyuncs.com/bilibili/cover/2026/12/08/c9904690811b413681d3af8372f6b93f.png",
        "duration": 183,
        "playCount": 1,
        "danmakuCount": 0,
        "createTime": "2026-12-08 18:23:47",
        "author": {
          "id": "2130246798290190337",
          "nickname": "文档测试",
          "avatar": ""
        }
      }
    ],
    "total": 1,
    "page": 1,
    "size": 10,
    "pages": 1
  },
  "timestamp": 1796725450792
}
```

**响应字段（`VideoCardVO`）**

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | string | 视频 ID |
| title | string | 标题 |
| coverUrl | string | OSS 封面 URL |
| duration | int | 时长（秒） |
| playCount | int | 播放量 |
| danmakuCount | int | 弹幕数 |
| createTime | string | 投稿时间，`yyyy-MM-dd HH:mm:ss` |
| author | object \| null | `UserBriefVO`，作者被删除时为 `null` |

**`UserBriefVO` 字段**

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | string | 用户 ID |
| nickname | string | 昵称 |
| avatar | string | 头像 URL |

**实现行为**

- 只查 `status = 1` 且未被逻辑删除的记录；
- `new` 排序：`create_time desc, id desc`；
- `hot` 排序：`play_count desc, create_time desc`；
- `categoryId` 只做**精确匹配**，父分区不会自动包含子分区；
- `userId` 查不到时返回空列表，不返回 404；
- 先分页查 `video`，再按 `user_id` 批量查 `user` 组装 `author`；
- 无数据时 `records: []`、`total: 0`、`pages: 0`。

**错误**

| HTTP | code | message | 场景 |
| --- | --- | --- | --- |
| 400 | 40000 | page 必须大于等于 1 | page < 1 |
| 400 | 40000 | size 最小为 1 / size 最大为 50 | size 越界 |
| 400 | 40000 | sort 只支持 new 或 hot | sort 非法 |
| 400 | 40002 | 参数类型不正确：xxx | categoryId / userId / page / size 不是数字 |
| 401 | 40100 | 请先登录 | 未登录 |
| 500 | 50000 | 服务器开小差了，请稍后再试 | 服务端异常 |

### 视频详情

`GET /videos/{id}`　需要登录

**用途**：播放页获取视频信息，**每次请求播放量 +1**。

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
    "id": "2130246956461588482",
    "title": "文档验证视频",
    "coverUrl": "https://java--9527.oss-cn-beijing.aliyuncs.com/bilibili/cover/2026/12/08/c9904690811b413681d3af8372f6b93f.png",
    "videoUrl": "https://java--9527.oss-cn-beijing.aliyuncs.com/bilibili/video/2026/12/08/9894628bae874c74ae615c703c7c3234.mp4",
    "description": "用于文档验证",
    "duration": 183,
    "categoryId": 11,
    "categoryName": "MAD·AMV",
    "playCount": 2,
    "danmakuCount": 0,
    "commentCount": 0,
    "likeCount": 0,
    "coinCount": 0,
    "favoriteCount": 0,
    "createTime": "2026-12-08 18:23:47",
    "author": {
      "id": "2130246798290190337",
      "nickname": "文档测试",
      "avatar": "",
      "signature": "",
      "gender": 1,
      "level": 0,
      "createTime": "2026-12-08 18:23:09"
    }
  },
  "timestamp": 1796725450868
}
```

**响应字段（`VideoDetailVO`）**

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | string | 视频 ID |
| title | string | 标题 |
| coverUrl | string | OSS 封面 URL |
| videoUrl | string | OSS 视频 URL，供 `<video>` 播放 |
| description | string | 简介，可能为空串 |
| duration | int | 时长（秒） |
| categoryId | int | 分区 ID |
| categoryName | string | 分区名，分区被删时为空串 `""` |
| playCount | int | 播放量，**已包含本次 +1** |
| danmakuCount | int | 弹幕数（当前恒为 0，弹幕模块未实现） |
| commentCount | int | 评论数（当前恒为 0，评论模块未实现） |
| likeCount | int | 点赞数（当前恒为 0，互动模块未实现） |
| coinCount | int | 投币数（当前恒为 0，互动模块未实现） |
| favoriteCount | int | 收藏数（当前恒为 0，互动模块未实现） |
| createTime | string | 投稿时间 |
| author | object \| null | `UserVO` 完整公开资料，用户被删除时为 `null` |

**`UserVO` 字段**：`id`(string)、`nickname`、`avatar`、`signature`、`gender`(int)、`level`(int)、`createTime`(string)。

**实现行为**

- 只允许查看 `status = 1` 且未逻辑删除的视频；
- 播放量用 `UPDATE video SET play_count = play_count + 1 WHERE id = ?` 原子自增，再重新查询返回，避免并发读改写丢失；
- `author` 用 `userMapper.selectById`，查不到返回 `null`。

**错误**

| HTTP | code | message | 场景 |
| --- | --- | --- | --- |
| 400 | 40002 | 参数类型不正确：id | id 不是数字 |
| 401 | 40100 | 请先登录 | 未登录 |
| 404 | 20002 | 视频不存在 | ID 查不到、已逻辑删除、或 `status != 1` |
| 500 | 50000 | 服务器开小差了，请稍后再试 | 服务端异常 |

---

## 4. 数据表

建表脚本：[`sql/video.sql`](../sql/video.sql)

### `category` 分区

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | INT | 主键，**人工指定**（`IdType.INPUT`），非雪花非自增 |
| parent_id | INT | 父分区 ID，一级分区为 0 |
| name | VARCHAR(32) | 分区名 |
| sort | INT | 排序，查询时升序 |
| status | TINYINT | 0 停用 / 1 启用 |

无 `deleted`、无时间字段。

### `video` 视频

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | BIGINT UNSIGNED | 主键，雪花（`IdType.ASSIGN_ID`） |
| user_id | BIGINT UNSIGNED | 投稿人 ID |
| category_id | INT | 分区 ID |
| title | VARCHAR(80) | 标题 |
| cover_url | VARCHAR(512) | OSS 封面 URL |
| video_url | VARCHAR(512) | OSS 视频 URL |
| description | VARCHAR(2000) | 简介 |
| duration | INT | 时长（秒） |
| play_count | INT | 播放量 |
| danmaku_count | INT | 弹幕数（冗余计数） |
| comment_count | INT | 评论数（冗余计数） |
| like_count | INT | 点赞数（冗余计数） |
| coin_count | INT | 投币数（冗余计数） |
| favorite_count | INT | 收藏数（冗余计数） |
| status | TINYINT | 0 待审核 / 1 已发布 / 2 已下架 |
| create_time | DATETIME(3) | 插入时自动填充 |
| update_time | DATETIME(3) | 插入和更新时自动填充 |
| deleted | TINYINT | 逻辑删除，`@TableLogic` 自动追加 `deleted = 0` |

**分区种子数据**

| id | parent_id | name | sort |
| --- | --- | --- | --- |
| 1 | 0 | 动画 | 1 |
| 11 | 1 | MAD·AMV | 1 |
| 12 | 1 | MMD·3D | 2 |
| 4 | 0 | 游戏 | 2 |
| 41 | 4 | 单机游戏 | 1 |
| 42 | 4 | 电子竞技 | 2 |

---

## 5. 待确认

| # | 问题 | 现状 |
| --- | --- | --- |
| 1 | 上传接口 `type` 之外的扩展方式 | 当前 `type` 只接受 `cover` / `video`，新增类型需改 `UploadServiceImpl.RULES` 常量 |
| 2 | 视频审核流程 | 当前投稿即 `status = 1` 直接发布，无审核。`status` 的 `0 待审核`、`2 已下架` 无任何接口可设置 |
| 3 | 视频编辑 / 删除 | 无对应接口 |
| 4 | `duration` 可信度 | 当前完全信任客户端传值，服务端不做探测 |
| 5 | 列表 `size` 上限 50 与分页插件 `maxLimit` 500 的关系 | DTO 的 50 先生效，插件的 500 不会触发 |
| 6 | OSS 配置位置 | 当前 `aliyun.oss.*` 明文写在 `application-dev.yaml`，与「AccessKey 只从环境变量读取」的安全建议不一致 |
