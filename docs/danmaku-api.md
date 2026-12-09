# 弹幕模块 API 文档（`bilibili-danmaku`）

> 实现状态：**待实现**（契约已确定，代码待开发）
> 职责：弹幕拉取、发送、删除
> 公共约定（响应体、鉴权、错误码、ID 与时间）见 [README.md](./README.md)，本文档只写模块差异。

## 目录

- [0. 接口清单](#0-接口清单)
- [1. 通用约定](#1-通用约定)
- [2. 拉取弹幕](#2-拉取弹幕)
- [3. 发送弹幕](#3-发送弹幕)
- [4. 删除弹幕](#4-删除弹幕)
- [5. 数据表](#5-数据表)
- [6. 错误码](#6-错误码)
- [7. 流程串联](#7-流程串联)
- [8. 待确认](#8-待确认)

---

## 0. 接口清单

| 方法 | 路径 | 鉴权 | 职责 | 说明 |
| --- | --- | --- | --- | --- |
| GET | `/videos/{id}/danmaku` | 是 | 弹幕拉取 | 拉取某视频的弹幕，可按时间片过滤 |
| POST | `/videos/{id}/danmaku` | 是 | 弹幕发送 | 发送一条弹幕 |
| DELETE | `/videos/{id}/danmaku/{danmakuId}` | 是 | 弹幕删除 | 删除自己的弹幕（逻辑删除） |

**为什么是这 3 个：**

- 播放器只需要「拉取」和「发送」两件事；
- 允许用户撤回自己发错的弹幕，所以有 `DELETE`；
- 弹幕挂在视频下，路径统一为 `/videos/{id}/danmaku`，与视频模块的 `/videos`、`/videos/{id}` 风格一致；
- 不做弹幕点赞、举报、屏蔽词管理，这些不属于基础链路。

**本批不包含**：评论（[comment-api.md](./comment-api.md)）、点赞投币收藏（[interaction-api.md](./interaction-api.md)）。

---

## 1. 通用约定

### 1.1 鉴权

3 个接口**全部需要登录**。`SaTokenConfig` 拦截 `/**`，只放行 `/auth/login`、`/auth/register`、`/auth/isLogin`、`/error`，本模块路径自动被覆盖，无需额外配置。

用户 ID 一律从 token 取 `StpUtil.getLoginIdAsLong()`，**不接受前端传**。

### 1.2 统一响应体

复用 `Result<T>`：

```json
{
  "code": 0,
  "message": "ok",
  "data": {},
  "timestamp": 1796815828523
}
```

### 1.3 路径参数

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | long | 是 | 视频 ID |
| danmakuId | long | 是 | 弹幕 ID（仅删除接口） |

路径参数不是数字时返回 `400 / 40002`。

### 1.4 视频校验

`GET` 与 `POST` 都需要先校验视频存在且 `status = 1`，否则返回 `20002`。

校验通过注入 `VideoMapper` 直接查询，**不调 HTTP**。

### 1.5 与视频模块的边界

| 事项 | 归属 |
| --- | --- |
| `video.danmaku_count` 自增 / 自减 | 本模块在发送 / 删除成功后原子更新 |
| 详情接口返回 `danmakuCount` | 视频模块 `GET /videos/{id}` **已返回该字段**，本模块无需改动 |
| 列表接口返回 `danmakuCount` | 视频模块 `GET /videos` **已返回该字段**，本模块无需改动 |

---

## 2. 拉取弹幕

`GET /videos/{id}/danmaku`　需要登录

**用途**：播放器进入视频页时拉取弹幕，按 `time` 渲染到时间轴。

**路径参数**

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | long | 是 | 视频 ID |

**Query 参数（`DanmakuQueryDTO`）**

| 参数 | 类型 | 必填 | 默认 | 约束 | 说明 |
| --- | --- | --- | --- | --- | --- |
| start | number | 否 | - | ≥ 0 | 起始时间点（秒，含），只返回 `time >= start` |
| end | number | 否 | - | ≥ 0 | 结束时间点（秒，含），只返回 `time <= end` |

- 两者都不传时返回该视频**全部**弹幕；
- 只传 `start` 时返回 `time >= start`；
- 只传 `end` 时返回 `time <= end`；
- 两者都传时要求 `start <= end`，否则返回 `400 / 40000`。

**成功响应** `200`

```json
{
  "code": 0,
  "message": "ok",
  "data": [
    {
      "id": "1960011223344556677",
      "time": 12.35,
      "content": "这里作画真的绝了",
      "color": 16777215,
      "type": 1
    },
    {
      "id": "1960011223344556688",
      "time": 12.80,
      "content": "前方高能",
      "color": 16711680,
      "type": 2
    }
  ],
  "timestamp": 1796815828523
}
```

**响应字段（`DanmakuVO`）**

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | string | 弹幕 ID（雪花，序列化为字符串） |
| time | number | 视频内时间点（秒，2 位小数） |
| content | string | 弹幕文本 |
| color | int | 颜色，十进制 RGB |
| type | int | 1 滚动 / 2 顶部 / 3 底部 |

**规则**

- 只返回 `status = 1` 且未被逻辑删除的弹幕；
- 按 `time asc, id asc` 排序；
- **不分页**：量大时用 `start` / `end` 按时间片拉取；
- **不返回发送者信息**：播放器不展示头像昵称，减少响应体；
- 视频不存在、已删除或未发布时返回 `20002`，**不返回空数组**（避免前端把「视频没了」误判成「还没有弹幕」）；
- 视频存在但没有弹幕时返回空数组 `[]`，不是 `null`。

**错误**

| HTTP | code | message | 场景 |
| --- | --- | --- | --- |
| 400 | 40000 | start 不能小于 0 / end 不能小于 0 | 时间片为负 |
| 400 | 40000 | start 不能大于 end | `start > end` |
| 400 | 40002 | 参数类型不正确：id / start / end | 参数不是数字 |
| 401 | 40100 | 请先登录 | 未登录 |
| 404 | 20002 | 视频不存在 | 视频查不到、已逻辑删除、或 `status != 1` |
| 500 | 50000 | 服务器开小差了，请稍后再试 | 服务端异常 |

---

## 3. 发送弹幕

`POST /videos/{id}/danmaku`　需要登录

**用途**：用户在播放器里发送一条弹幕。

**路径参数**

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | long | 是 | 视频 ID |

**请求体（`DanmakuCreateDTO`）**

| 字段 | 类型 | 必填 | 默认 | 约束 | 说明 |
| --- | --- | --- | --- | --- | --- |
| content | string | 是 | - | `@NotBlank`，`@Size(max=100)` | 弹幕文本 |
| time | number | 是 | - | `@NotNull`，`@DecimalMin("0")` | 视频内时间点（秒，最多 2 位小数） |
| color | int | 否 | 16777215 | `@Min(0)` `@Max(16777215)` | 颜色，十进制 RGB |
| type | int | 否 | 1 | `@Min(1)` `@Max(3)` | 1 滚动 / 2 顶部 / 3 底部 |

**请求示例**

```json
{
  "content": "这里作画真的绝了",
  "time": 12.35,
  "color": 16777215,
  "type": 1
}
```

**成功响应** `200`

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "id": "1960011223344556677",
    "danmakuCount": 33
  },
  "timestamp": 1796815828523
}
```

**响应字段（`DanmakuCreateVO`）**

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | string | 新弹幕 ID（雪花，序列化为字符串） |
| danmakuCount | int | 视频最新弹幕总数（发送成功后已 +1） |

**规则**

- `userId` 从 token 取，**不接受前端传**；
- 发送前校验视频存在且 `status = 1`，否则 `20002`；
- `content` 去首尾空格后不能为空；长度按**字符数**计，超过 100 返回 `40000`；
- `time` 不能超过视频 `duration`，超出返回 `40000`；
- 弹幕**直接发布**（`status = 1`），不做审核、不做敏感词过滤；
- 发送成功后 `video.danmaku_count` 原子 `+1`；
- 不限制作者给自己发弹幕；
- 不限制发送频率。

**错误**

| HTTP | code | message | 场景 |
| --- | --- | --- | --- |
| 400 | 40000 | 弹幕内容不能为空 / 弹幕内容最长 100 字 | content 校验失败 |
| 400 | 40000 | 时间点不能为空 | time 为 null |
| 400 | 40000 | 时间点不能小于 0 | time < 0 |
| 400 | 40000 | 时间点不能超过视频时长 | time > video.duration |
| 400 | 40000 | 颜色取值必须在 0-16777215 之间 | color 越界 |
| 400 | 40000 | 弹幕类型只能是 1、2、3 | type 越界 |
| 400 | 40003 | 请求体格式错误 | JSON 语法错误 |
| 401 | 40100 | 请先登录 | 未登录 |
| 404 | 20002 | 视频不存在 | 视频查不到、已删除、未发布 |
| 500 | 50000 | 服务器开小差了，请稍后再试 | 服务端异常 |

---

## 4. 删除弹幕

`DELETE /videos/{id}/danmaku/{danmakuId}`　需要登录

**用途**：用户撤回自己发送的弹幕。

**路径参数**

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | long | 是 | 视频 ID |
| danmakuId | long | 是 | 弹幕 ID |

**请求参数**：无

**成功响应** `200`

```json
{
  "code": 0,
  "message": "ok",
  "data": null,
  "timestamp": 1796815828523
}
```

**规则**

- 只能删除**自己发送的**弹幕，删除他人弹幕返回 `40300`；
- 删除采用**逻辑删除**（`deleted = 1`），不物理删除；
- 删除成功后 `video.danmaku_count` 原子 `-1`，用 `GREATEST(danmaku_count - 1, 0)` 防止减为负数；
- 弹幕不存在、已删除、或不属于该视频时返回 `20003`；
- 重复删除同一条弹幕返回 `20003`（已删除的记录查不到）。

**错误**

| HTTP | code | message | 场景 |
| --- | --- | --- | --- |
| 400 | 40002 | 参数类型不正确：id / danmakuId | 参数不是数字 |
| 401 | 40100 | 请先登录 | 未登录 |
| 403 | 40300 | 没有权限执行该操作 | 试图删除他人的弹幕 |
| 404 | 20003 | 弹幕不存在 | 弹幕查不到、已删除、或不属于该视频 |
| 500 | 50000 | 服务器开小差了，请稍后再试 | 服务端异常 |

---

## 5. 数据表

建表脚本：[`sql/danmaku.sql`](../sql/danmaku.sql)，已创建。

### `danmaku` 弹幕

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | BIGINT UNSIGNED | 主键，雪花 |
| video_id | BIGINT UNSIGNED | 视频 ID |
| user_id | BIGINT UNSIGNED | 发送人 ID |
| content | VARCHAR(100) | 弹幕文本 |
| time | DECIMAL(10,2) | 视频内时间点（秒） |
| color | INT | 颜色，十进制 RGB，默认 16777215 |
| type | TINYINT | 1 滚动 / 2 顶部 / 3 底部 |
| status | TINYINT | 0 隐藏 / 1 正常 |
| create_time | DATETIME(3) | 创建时间 |
| deleted | TINYINT | 逻辑删除，0 未删除 / 1 已删除 |

索引：`PRIMARY KEY (id)`、`KEY idx_video_time (video_id, time)`、`KEY idx_user (user_id)`

**说明**

- 无 `update_time`：弹幕不支持编辑；
- `time` 用 `DECIMAL(10,2)` 而非 `DOUBLE`，避免 `12.35` 出现浮点误差；Java 侧对应 `BigDecimal`；
- `idx_video_time` 支撑「按视频 + 时间片」的查询，是唯一的读路径；
- `video.danmaku_count` 是**冗余计数**，与 `danmaku` 表同步更新，读取时直接读 `video` 表，不做 `COUNT(*)`。

---

## 6. 错误码

在 `ResultCode` 视频域（2xxxx）追加：

| code | HTTP | message | 场景 |
| --- | --- | --- | --- |
| 20003 | 404 | 弹幕不存在 | 弹幕查不到、已删除、或不属于该视频 |

通用错误码沿用：`40000`、`40002`、`40003`、`40100`、`40300`、`50000`。

> 删除他人弹幕复用已定义的 `40300`（没有权限执行该操作），不新增错误码。

---

## 7. 流程串联

```bash
BASE=http://localhost:8080
TOKEN=<登录后拿到的 token>
VID=<视频 id>

# 1. 进入视频页，拉全量弹幕
curl -s "$BASE/videos/$VID/danmaku" -H "satoken: $TOKEN"

# 2. 只拉 0-60 秒的弹幕（按时间片预取）
curl -s "$BASE/videos/$VID/danmaku?start=0&end=60" -H "satoken: $TOKEN"

# 3. 发一条弹幕
curl -s -X POST "$BASE/videos/$VID/danmaku" \
  -H "satoken: $TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"content":"这里作画真的绝了","time":12.35,"color":16777215,"type":1}'

# 4. 再拉一次，应该能看到刚发的那条
curl -s "$BASE/videos/$VID/danmaku?start=12&end=13" -H "satoken: $TOKEN"

# 5. 删除自己发的弹幕（DID 用第 3 步返回的 id）
DID=<弹幕 id>
curl -s -X DELETE "$BASE/videos/$VID/danmaku/$DID" -H "satoken: $TOKEN"
```

**验收顺序：**

1. 空视频拉弹幕返回 `[]`，不是 `null`；
2. 发送 `time=12.35` 的弹幕成功，返回 `danmakuCount` 增加 1；
3. 拉全量能看到该弹幕，`time` 精确为 `12.35`；
4. 拉 `start=12&end=13` 能命中，拉 `start=13&end=20` 命中不到；
5. 调用 `GET /videos/{id}` 详情，`danmakuCount` 已同步；
6. 对不存在的视频发送弹幕返回 `404 / 20002`；
7. 发送超长内容（101 字符）返回 `400 / 40000`；
8. 删除自己刚发的弹幕成功，`danmakuCount` 减 1；
9. 删除他人弹幕返回 `403 / 40300`。

---

## 8. 待确认

| # | 问题 | 当前处理方式 | 影响 |
| --- | --- | --- | --- |
| 1 | 弹幕是否需要审核或敏感词过滤 | **不做**，发送即发布 | 若需要，发送接口要加 `status = 0` 待审核分支，拉取只返回已审核 |
| 2 | 是否需要发送频率限制 | **不做** | 若需要，需明确阈值与超限错误码 |
| 3 | 拉取全量的量级 | 按「全量 + 可选时间片」设计 | 单视频弹幕上万时需强制分片或改二进制协议 |
| 4 | 是否需要在拉取响应中返回发送者信息 | **不返回** | 若要做「弹幕发送者主页跳转」，需增加 `user` 字段 |
| 5 | 视频被下架后能否删除自己的弹幕 | 删除接口**不校验视频状态**，只校验弹幕归属 | 若要求视频必须已发布，需增加 `20002` 分支 |
| 6 | 是否需要「我的弹幕」列表 | **不做** | 若需要，需增加分页接口 |

---

## 附录：与现有模块的关系

| 模块 | 关系 |
| --- | --- |
| `bilibili-video` | 提供 `video` 表与 `danmaku_count` 字段；本模块注入 `VideoMapper` 校验视频、更新计数 |
| `bilibili-user` | 提供认证与 token，发送者 ID 从 token 取 |
| `bilibili-comment` | 同属视频子资源，未实现 |
| `bilibili-interaction` | 点赞、投币、收藏，已实现 |
