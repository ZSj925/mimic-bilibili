# 评论模块 API 文档（`bilibili-comment`）

> 实现状态：**待实现**（契约已确定，代码待开发）
> 职责：评论、回复
> 公共约定（响应体、鉴权、错误码、ID 与时间、分页）见 [README.md](./README.md)，本文档只写模块差异。

## 目录

- [0. 接口清单](#0-接口清单)
- [1. 通用约定](#1-通用约定)
- [2. 评论列表](#2-评论列表)
- [3. 发表评论](#3-发表评论)
- [4. 删除评论](#4-删除评论)
- [5. 数据表](#5-数据表)
- [6. 错误码](#6-错误码)
- [7. 流程串联](#7-流程串联)
- [8. 待确认](#8-待确认)

---

## 0. 接口清单

| 方法 | 路径 | 鉴权 | 职责 | 说明 |
| --- | --- | --- | --- | --- |
| GET | `/videos/{id}/comments` | 是 | 评论列表 | 分页，一级评论内联前几条回复 |
| POST | `/videos/{id}/comments` | 是 | 发表评论 | 通过 `parentId` 区分一级评论与回复 |
| DELETE | `/videos/{id}/comments/{commentId}` | 是 | 删除评论 | 删除自己的评论（逻辑删除） |

**为什么是这 3 个：**

- 评论的核心是「看」和「发」，列表 + 发表即可跑通链路；
- 回复不单独开接口，复用发表评论，通过 `parentId` 区分；
- 允许用户删除自己发错的评论，所以有 `DELETE`；
- 不做编辑（编辑会破坏「回复」的上下文语义）；
- 不做评论点赞，`comment.like_count` 字段仅预留。

**本批不包含**：弹幕（[danmaku-api.md](./danmaku-api.md)）、点赞投币收藏（[interaction-api.md](./interaction-api.md)）。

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
  "timestamp": 1796819824326
}
```

### 1.3 分页结构

列表接口返回 `PageVO<T>`：

```json
{
  "records": [],
  "total": 0,
  "page": 1,
  "size": 10,
  "pages": 0
}
```

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| records | array | 当前页数据 |
| total | long | 总条数 |
| page | long | 当前页码，从 1 开始 |
| size | long | 每页条数 |
| pages | long | 总页数，`size > 0 ? (total + size - 1) / size : 0` |

**`total` 只统计一级评论数，不含回复。**

### 1.4 路径参数

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | long | 是 | 视频 ID |
| commentId | long | 是 | 评论 ID（仅删除接口） |

路径参数不是数字时返回 `400 / 40002`。

### 1.5 视频校验

`GET` 与 `POST` 都需要先校验视频存在且 `status = 1`，否则返回 `20002`。

校验通过注入 `VideoMapper` 直接查询，**不调 HTTP**。

### 1.6 与视频模块的边界

| 事项 | 归属 |
| --- | --- |
| `video.comment_count` 自增 / 自减 | 本模块在发表 / 删除成功后原子更新 |
| 详情接口返回 `commentCount` | 视频模块 `GET /videos/{id}` **已返回该字段**，本模块无需改动 |
| 列表接口不返回 `commentCount` | 视频模块 `VideoCardVO` 无该字段，本模块不改 |

---

## 2. 评论列表

`GET /videos/{id}/comments`　需要登录

**用途**：视频详情页的评论区，展示一级评论及其前几条回复。

**路径参数**

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | long | 是 | 视频 ID |

**Query 参数（`CommentQueryDTO`）**

| 参数 | 类型 | 必填 | 默认 | 约束 | 说明 |
| --- | --- | --- | --- | --- | --- |
| page | long | 否 | 1 | `@Min(1)` | 页码 |
| size | long | 否 | 10 | `@Min(1)` `@Max(50)` | 每页一级评论数 |
| sort | string | 否 | `new` | `@Pattern("new\|hot")` | `new` 最新 / `hot` 最热 |
| replyLimit | int | 否 | 3 | `@Min(0)` `@Max(10)` | 每条一级评论内联返回的回复数 |

**成功响应** `200`

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "records": [
      {
        "id": "1970011223344556677",
        "content": "这个转场我看了三遍",
        "createTime": "2026-12-09 20:15:08",
        "likeCount": 0,
        "replyCount": 2,
        "author": {
          "id": "1900534264412372993",
          "nickname": "星野アキラ",
          "avatar": "https://api.dicebear.com/7.x/adventurer/png?seed=akira0721"
        },
        "replies": [
          {
            "id": "1970011223344556699",
            "content": "同感，分镜太强了",
            "createTime": "2026-12-09 20:20:33",
            "author": {
              "id": "1970011223344556688",
              "nickname": "夜行性の猫",
              "avatar": ""
            },
            "replyToUser": {
              "id": "1900534264412372993",
              "nickname": "星野アキラ",
              "avatar": "https://api.dicebear.com/7.x/adventurer/png?seed=akira0721"
            }
          }
        ]
      }
    ],
    "total": 8,
    "page": 1,
    "size": 10,
    "pages": 1
  },
  "timestamp": 1796819824326
}
```

**响应字段（`CommentVO`）**

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | string | 评论 ID（雪花，序列化为字符串） |
| content | string | 评论内容 |
| createTime | string | 发表时间，`yyyy-MM-dd HH:mm:ss` |
| likeCount | int | 评论点赞数，当前恒为 0（不实现评论点赞） |
| replyCount | int | 该一级评论的回复总数，**不受 `replyLimit` 影响** |
| author | object \| null | `UserBriefVO`：`id`、`nickname`、`avatar`；用户被删时为 `null` |
| replies | array | 内联回复列表，最多 `replyLimit` 条，按 `createTime asc, id asc` 排序 |

**响应字段（`CommentReplyVO`）**

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | string | 回复 ID |
| content | string | 回复内容 |
| createTime | string | 回复时间 |
| author | object \| null | 回复者 `UserBriefVO` |
| replyToUser | object \| null | 被回复者 `UserBriefVO`，可能为 `null` |

**规则**

- `total` 是**一级评论总数**，不含回复；
- 只返回 `status = 1` 且未被逻辑删除的评论；
- `sort=new`：`create_time desc, id desc`；
- `sort=hot`：`like_count desc, create_time desc`。由于当前不实现评论点赞，`like_count` 恒为 0，**`hot` 与 `new` 结果实际相同**，保留参数是为不改接口契约；
- `replyLimit=0` 时 `replies` 返回空数组 `[]`；
- 视频不存在、已删除或未发布时返回 `20002`，**不返回空列表**；
- 视频存在但没有评论时返回 `records: []`、`total: 0`、`pages: 0`；
- 作者按 `user_id` 去重后批量查 `user` 表，避免 N+1。

**错误**

| HTTP | code | message | 场景 |
| --- | --- | --- | --- |
| 400 | 40000 | page 必须大于等于 1 | page < 1 |
| 400 | 40000 | size 最小为 1 / size 最大为 50 | size 越界 |
| 400 | 40000 | sort 只支持 new 或 hot | sort 非法 |
| 400 | 40000 | replyLimit 最小为 0 / replyLimit 最大为 10 | replyLimit 越界 |
| 400 | 40002 | 参数类型不正确：id / page / size / replyLimit | 参数不是数字 |
| 401 | 40100 | 请先登录 | 未登录 |
| 404 | 20002 | 视频不存在 | 视频查不到、已逻辑删除、或 `status != 1` |
| 500 | 50000 | 服务器开小差了，请稍后再试 | 服务端异常 |

---

## 3. 发表评论

`POST /videos/{id}/comments`　需要登录

**用途**：发表一级评论，或回复某条一级评论。

**路径参数**

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | long | 是 | 视频 ID |

**请求体（`CommentCreateDTO`）**

| 字段 | 类型 | 必填 | 约束 | 说明 |
| --- | --- | --- | --- | --- |
| content | string | 是 | `@NotBlank`，`@Size(max=500)` | 评论内容 |
| parentId | long | 否 | - | 不传或传 `0` 表示一级评论；传值表示回复该评论 |
| replyToUserId | long | 否 | - | 回复的目标用户；仅 `parentId` 有值时生效 |

**请求示例（一级评论）**

```json
{
  "content": "这个转场我看了三遍"
}
```

**请求示例（回复）**

```json
{
  "content": "同感，分镜太强了",
  "parentId": "1970011223344556677",
  "replyToUserId": "1900534264412372993"
}
```

**成功响应** `200`

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "id": "1970011223344556699",
    "commentCount": 9
  },
  "timestamp": 1796819824326
}
```

**响应字段（`CommentCreateVO`）**

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | string | 新评论 / 回复 ID（雪花，序列化为字符串） |
| commentCount | int | 视频最新评论总数（发表成功后已 +1） |

**规则**

- `userId` 从 token 取，**不接受前端传**；
- 发表前校验视频存在且 `status = 1`，否则 `20002`；
- `parentId` 有值（非 null 且非 0）时校验该评论存在、`status = 1`、**属于同一视频**，否则 `20004`；
- **只支持两级**：`parentId` 指向的评论如果本身是回复（其 `parent_id != 0`），返回 `20005`；
- `content` 去首尾空格后不能为空，长度按**字符数**计，超过 500 返回 `40000`；
- 评论**直接发布**（`status = 1`），不做审核、不做敏感词过滤；
- 回复时若不传 `replyToUserId`，默认取父评论的作者；
- 发表成功后 `video.comment_count` 原子 `+1`；如果是回复，同时给父评论 `reply_count` 原子 `+1`；
- 不限制作者给自己的视频评论。

**错误**

| HTTP | code | message | 场景 |
| --- | --- | --- | --- |
| 400 | 40000 | 评论内容不能为空 / 评论内容最长 500 字 | content 校验失败 |
| 400 | 40000 | 只能回复一级评论 | `parentId` 指向的是回复 |
| 400 | 40003 | 请求体格式错误 | JSON 语法错误 |
| 400 | 40002 | 参数类型不正确：id / parentId / replyToUserId | 参数不是数字 |
| 401 | 40100 | 请先登录 | 未登录 |
| 404 | 20002 | 视频不存在 | 视频查不到、已删除、未发布 |
| 404 | 20004 | 评论不存在 | `parentId` 对应的评论不存在、已删除、或不属于该视频 |
| 500 | 50000 | 服务器开小差了，请稍后再试 | 服务端异常 |

---

## 4. 删除评论

`DELETE /videos/{id}/comments/{commentId}`　需要登录

**用途**：删除自己发表的评论或回复。

**路径参数**

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | long | 是 | 视频 ID |
| commentId | long | 是 | 评论 ID |

**请求参数**：无

**成功响应** `200`

```json
{
  "code": 0,
  "message": "ok",
  "data": null,
  "timestamp": 1796819824326
}
```

**规则**

- 只能删除**自己发表的**评论，删除他人评论返回 `40300`；
- 删除采用**逻辑删除**（`deleted = 1`），不物理删除；
- 删除成功后 `video.comment_count` 原子 `-1`，用 `GREATEST(comment_count - 1, 0)` 防止减为负数；
- 如果删除的是**回复**，同时给父评论 `reply_count` 原子 `-1`，同样用 `GREATEST` 兜底；
- 如果删除的是**一级评论**，其下所有回复**不做级联删除**，但父评论已不可见，回复自然也不再展示（列表按 `parent_id` 查回复，父评论不在结果中）；
- 评论不存在、已删除、或不属于该视频时返回 `20004`；
- 重复删除同一条评论返回 `20004`（已删除的记录查不到）。

**错误**

| HTTP | code | message | 场景 |
| --- | --- | --- | --- |
| 400 | 40002 | 参数类型不正确：id / commentId | 参数不是数字 |
| 401 | 40100 | 请先登录 | 未登录 |
| 403 | 40300 | 没有权限执行该操作 | 试图删除他人的评论 |
| 404 | 20004 | 评论不存在 | 评论查不到、已删除、或不属于该视频 |
| 500 | 50000 | 服务器开小差了，请稍后再试 | 服务端异常 |

---

## 5. 数据表

建表脚本：[`sql/comment.sql`](../sql/comment.sql)，已创建。

### `comment` 评论

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | BIGINT UNSIGNED | 主键，雪花 |
| video_id | BIGINT UNSIGNED | 视频 ID |
| user_id | BIGINT UNSIGNED | 评论人 ID |
| parent_id | BIGINT UNSIGNED | 父评论 ID，`0` 为一级评论 |
| reply_to_user_id | BIGINT UNSIGNED | 被回复用户 ID，仅回复有值，可为 NULL |
| content | VARCHAR(500) | 评论内容 |
| like_count | INT | 评论点赞数，当前恒为 0 |
| reply_count | INT | 该评论的回复数，仅一级评论有意义 |
| status | TINYINT | 0 隐藏 / 1 正常 |
| create_time | DATETIME(3) | 创建时间 |
| deleted | TINYINT | 逻辑删除，0 未删除 / 1 已删除 |

索引：`PRIMARY KEY (id)`、`KEY idx_video_parent_create (video_id, parent_id, create_time)`、`KEY idx_parent (parent_id)`、`KEY idx_user (user_id)`

**说明**

- 两级结构用 `parent_id` 表达，不建单独的回复表；
- `like_count` 当前恒为 0，保留是为后续加评论点赞时不改表；
- `reply_count` 只对一级评论有意义，回复的该字段恒为 0；
- `idx_video_parent_create` 支撑「按视频查一级评论并按时间排序」这一主要读路径；
- `video.comment_count` 是**冗余计数**，与 `comment` 表同步更新，读取时直接读 `video` 表，不做 `COUNT(*)`。

---

## 6. 错误码

在 `ResultCode` 视频域（2xxxx）追加：

| code | HTTP | message | 场景 |
| --- | --- | --- | --- |
| 20004 | 404 | 评论不存在 | 评论查不到、已删除、或不属于该视频 |
| 20005 | 400 | 只能回复一级评论 | `parentId` 指向的是回复 |

通用错误码沿用：`40000`、`40002`、`40003`、`40100`、`40300`、`50000`。

> 删除他人评论复用已定义的 `40300`（没有权限执行该操作），不新增错误码。

---

## 7. 流程串联

```bash
BASE=http://localhost:8080
TOKEN=<登录后拿到的 token>
VID=<视频 id>

# 1. 看评论区（默认最新，每条带 3 条回复）
curl -s "$BASE/videos/$VID/comments" -H "satoken: $TOKEN"

# 2. 翻页 + 不内联回复
curl -s "$BASE/videos/$VID/comments?page=1&size=10&replyLimit=0" -H "satoken: $TOKEN"

# 3. 发一级评论
curl -s -X POST "$BASE/videos/$VID/comments" \
  -H "satoken: $TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"content":"这个转场我看了三遍"}'

# 4. 回复上面那条评论（CID 用第 3 步返回的 id）
CID=<一级评论 id>
curl -s -X POST "$BASE/videos/$VID/comments" \
  -H "satoken: $TOKEN" \
  -H 'Content-Type: application/json' \
  -d "{\"content\":\"同感，分镜太强了\",\"parentId\":\"$CID\"}"

# 5. 删除自己发的评论
curl -s -X DELETE "$BASE/videos/$VID/comments/$CID" -H "satoken: $TOKEN"
```

**验收顺序：**

1. 空视频评论列表返回 `records: []`、`total: 0`；
2. 发一级评论成功，`commentCount` +1；
3. 列表能看到该评论，`replyCount = 0`，`replies: []`；
4. 回复该评论成功，`commentCount` +1，父评论 `replyCount = 1`；
5. 列表里父评论的 `replies` 包含这条回复，`replyToUser` 为父评论作者；
6. 调用 `GET /videos/{id}` 详情，`commentCount` 已同步；
7. 对不存在的 `parentId` 回复返回 `404 / 20004`；
8. 回复一条回复返回 `400 / 20005`；
9. 删除自己的评论成功，`commentCount` -1；
10. 删除他人评论返回 `403 / 40300`。

---

## 8. 待确认

| # | 问题 | 当前处理方式 | 影响 |
| --- | --- | --- | --- |
| 1 | `hot` 排序的实际语义 | 因不实现评论点赞，`like_count` 恒为 0，`hot` 与 `new` 结果相同 | 若后续加评论点赞，需调整排序字段 |
| 2 | 评论是否需要审核或敏感词过滤 | **不做**，发表即发布 | 若需要，需加 `status = 0` 待审核分支 |
| 3 | 删除一级评论时是否级联删除其回复 | **不级联**，回复记录保留但不再展示 | 若需要级联，删除逻辑要加一步批量逻辑删除 |
| 4 | 是否需要「查看全部回复」的独立接口 | **不做**，只能通过 `replyLimit` 内联 | 若需要，需增加 `GET /comments/{id}/replies` 分页接口 |
| 5 | 评论点赞 | **不做**，`like_count` 恒为 0 | 若需要，需新建 `comment_like` 表与接口 |
| 6 | 是否需要「我的评论」列表 | **不做** | 若需要，需增加分页接口 |

---

## 附录：与现有模块的关系

| 模块 | 关系 |
| --- | --- |
| `bilibili-video` | 提供 `video` 表与 `comment_count` 字段；本模块注入 `VideoMapper` 校验视频、更新计数 |
| `bilibili-user` | 提供 `user` 表；本模块注入 `UserMapper` 批量查作者信息 |
| `bilibili-danmaku` | 同属视频子资源，已实现 |
| `bilibili-interaction` | 点赞、投币、收藏，已实现 |
