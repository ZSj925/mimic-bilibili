# 互动模块 API 文档（`bilibili-interaction`）

> 实现状态：**待实现**（契约已确定，代码待开发）
> 职责：点赞、投币、收藏
> 公共约定（响应体、鉴权、错误码、ID 与时间）见 [README.md](./README.md)，本文档只写模块差异。

## 目录

- [0. 接口清单](#0-接口清单)
- [1. 通用约定](#1-通用约定)
- [2. 点赞](#2-点赞)
- [3. 投币](#3-投币)
- [4. 收藏](#4-收藏)
- [5. 互动状态](#5-互动状态)
- [6. 数据表](#6-数据表)
- [7. 错误码](#7-错误码)
- [8. 流程串联](#8-流程串联)
- [9. 待确认](#9-待确认)

---

## 0. 接口清单

| 方法 | 路径 | 鉴权 | 职责 | 说明 |
| --- | --- | --- | --- | --- |
| POST | `/videos/{id}/like` | 是 | 点赞 | 点赞（幂等） |
| DELETE | `/videos/{id}/like` | 是 | 点赞 | 取消点赞（幂等） |
| POST | `/videos/{id}/coin` | 是 | 投币 | 投币，1-2 枚 |
| POST | `/videos/{id}/favorite` | 是 | 收藏 | 收藏（幂等） |
| DELETE | `/videos/{id}/favorite` | 是 | 收藏 | 取消收藏（幂等） |
| GET | `/videos/{id}/interaction` | 是 | 状态查询 | 查询当前用户对该视频的互动状态 |

**为什么是这 6 个：**

- 点赞、投币、收藏是看视频后的三个核心动作，对应 `video` 表已有的 `like_count`、`coin_count`、`favorite_count`；
- 点赞和收藏需要能取消，所以各有一个 `DELETE`；
- 投币不可撤销（硬币一旦投出即被消耗），所以只有 `POST`；
- 前端刷新页面后需要知道当前用户是否已点赞/投币/收藏，所以需要状态查询接口；
- 「三连」不单独做接口，由客户端依次调用点赞、投币、收藏三个接口完成。

---

## 1. 通用约定

### 1.1 鉴权

6 个接口**全部需要登录**。`SaTokenConfig` 拦截 `/**`，只放行 `/auth/login`、`/auth/register`、`/auth/isLogin`、`/error`，本模块路径自动被覆盖，无需额外配置。

用户 ID 一律从 token 取 `StpUtil.getLoginIdAsLong()`，**不接受前端传**。

### 1.2 统一响应体

复用 `Result<T>`：

```json
{
  "code": 0,
  "message": "ok",
  "data": {},
  "timestamp": 1796725450792
}
```

### 1.3 路径参数

6 个接口的 `id` 均为视频 ID：

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | long | 是 | 视频 ID，路径参数 |

`id` 不是数字时返回 `400 / 40002`。

### 1.4 幂等性

| 接口 | 幂等性 | 说明 |
| --- | --- | --- |
| `POST /videos/{id}/like` | **幂等** | 已点赞再次调用返回成功，`likeCount` 不重复增加 |
| `DELETE /videos/{id}/like` | **幂等** | 未点赞调用返回成功，`likeCount` 不减为负 |
| `POST /videos/{id}/favorite` | **幂等** | 同点赞 |
| `DELETE /videos/{id}/favorite` | **幂等** | 同取消点赞 |
| `POST /videos/{id}/coin` | **非幂等** | 每次调用都会扣硬币、加计数，重复调用会继续投币 |

**实现约束：**

- `video_like`、`video_coin`、`video_favorite` 三张表均有 `UNIQUE KEY uk_user_video (user_id, video_id)`，重复插入由唯一索引兜底，捕获 `DuplicateKeyException` 视为幂等成功；
- 计数更新使用 `UPDATE video SET like_count = like_count + 1 WHERE id = ?` 原子语句，不做「先查后写」；
- 取消操作用 `GREATEST(x - 1, 0)` 防止减为负数；
- 投币需要事务：**扣余额 → 插/更新投币记录 → 加计数** 三步在同一事务内，任一步失败全部回滚。

### 1.5 视频校验

6 个接口都需要先校验视频存在且 `status = 1`，否则返回 `30001`。

校验通过注入 `VideoMapper` 直接查询，**不调 HTTP**。

---

## 2. 点赞

### 2.1 点赞

`POST /videos/{id}/like`　需要登录

**请求参数**：无（除路径参数 `id`）

**成功响应** `200`

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "liked": true,
    "likeCount": 121
  },
  "timestamp": 1796725450792
}
```

**响应字段（`LikeVO`）**

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| liked | boolean | 当前用户是否已点赞，点赞成功后恒为 `true` |
| likeCount | int | 视频最新点赞总数 |

**规则**

- 作者可以给自己的视频点赞；
- 已点赞再次调用返回成功，`likeCount` 不变（幂等）；
- 只允许对 `status = 1` 的视频点赞。

**错误**

| HTTP | code | message | 场景 |
| --- | --- | --- | --- |
| 400 | 40002 | 参数类型不正确：id | id 不是数字 |
| 401 | 40100 | 请先登录 | 未登录 |
| 404 | 30001 | 视频不存在 | 视频查不到、已逻辑删除、或 `status != 1` |
| 500 | 50000 | 服务器开小差了，请稍后再试 | 服务端异常 |

### 2.2 取消点赞

`DELETE /videos/{id}/like`　需要登录

**请求参数**：无（除路径参数 `id`）

**成功响应** `200`

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "liked": false,
    "likeCount": 120
  },
  "timestamp": 1796725450792
}
```

**响应字段**：同 `LikeVO`，`liked` 恒为 `false`。

**规则**

- 未点赞调用返回成功，`likeCount` 不变（幂等）；
- `likeCount` 不会减为负数，SQL 层用 `GREATEST(like_count - 1, 0)` 兜底。

**错误**：同 2.1。

---

## 3. 投币

### 3.1 投币

`POST /videos/{id}/coin`　需要登录

**请求体（`CoinDTO`）**

| 字段 | 类型 | 必填 | 约束 | 默认 | 说明 |
| --- | --- | --- | --- | --- | --- |
| count | int | 否 | 1-2 | 1 | 本次投币数量 |

**请求示例**

```json
{
  "count": 2
}
```

**成功响应** `200`

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "coined": true,
    "coinCount": 32,
    "myCoinCount": 2,
    "remainCoin": 48
  },
  "timestamp": 1796725450792
}
```

**响应字段（`CoinVO`）**

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| coined | boolean | 当前用户是否已对该视频投过币 |
| coinCount | int | 视频收到的硬币总数（最新值） |
| myCoinCount | int | 当前用户对该视频累计投币数（1-2） |
| remainCoin | int | 当前用户剩余硬币余额 |

**规则**

- 每人每个视频**最多投 2 枚**，可分多次投（先投 1 再投 1，或一次投 2）；
- 累计投币数超过 2 时返回 `30003`；
- 余额不足时返回 `30002`，不扣款；
- 作者可以给自己的视频投币；
- 投币**不可撤销**，没有取消接口；
- 硬币从 `user.coin` 扣除，同步累加到 `video.coin_count`；
- 扣余额用条件更新 `UPDATE user SET coin = coin - ? WHERE id = ? AND coin >= ?`，影响行数为 0 即余额不足，避免并发超扣。

**错误**

| HTTP | code | message | 场景 |
| --- | --- | --- | --- |
| 400 | 40000 | count 必须是 1 或 2 | `count` 不在 1-2 |
| 400 | 40002 | 参数类型不正确：id | id 不是数字 |
| 400 | 30002 | 硬币余额不足 | `user.coin < count` |
| 400 | 30003 | 该视频投币数已达上限 | 累计投币数超过 2 |
| 401 | 40100 | 请先登录 | 未登录 |
| 404 | 30001 | 视频不存在 | 视频查不到、已删除、未发布 |
| 500 | 50000 | 服务器开小差了，请稍后再试 | 服务端异常 |

---

## 4. 收藏

### 4.1 收藏

`POST /videos/{id}/favorite`　需要登录

**请求参数**：无（除路径参数 `id`）

**成功响应** `200`

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "favorited": true,
    "favoriteCount": 46
  },
  "timestamp": 1796725450792
}
```

**响应字段（`FavoriteVO`）**

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| favorited | boolean | 当前用户是否已收藏，收藏成功后恒为 `true` |
| favoriteCount | int | 视频最新收藏总数 |

**规则**

- 作者可以给自己的视频收藏；
- 已收藏再次调用返回成功，`favoriteCount` 不变（幂等）；
- 只允许收藏 `status = 1` 的视频。

**错误**：同 2.1。

### 4.2 取消收藏

`DELETE /videos/{id}/favorite`　需要登录

**请求参数**：无（除路径参数 `id`）

**成功响应** `200`

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "favorited": false,
    "favoriteCount": 45
  },
  "timestamp": 1796725450792
}
```

**响应字段**：同 `FavoriteVO`，`favorited` 恒为 `false`。

**规则**

- 未收藏调用返回成功，`favoriteCount` 不变（幂等）；
- `favoriteCount` 不会减为负数。

**错误**：同 2.1。

---

## 5. 互动状态

`GET /videos/{id}/interaction`　需要登录

**用途**：前端进入视频页时一次性拿到当前用户对该视频的点赞、投币、收藏状态，避免发三次请求。

**请求参数**：无（除路径参数 `id`）

**成功响应** `200`

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "videoId": "1950123456789012345",
    "liked": false,
    "coined": true,
    "favorited": false,
    "myCoinCount": 2,
    "likeCount": 120,
    "coinCount": 30,
    "favoriteCount": 45
  },
  "timestamp": 1796725450792
}
```

**响应字段（`InteractionVO`）**

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| videoId | string | 视频 ID（雪花，序列化为字符串） |
| liked | boolean | 当前用户是否已点赞 |
| coined | boolean | 当前用户是否已投币 |
| favorited | boolean | 当前用户是否已收藏 |
| myCoinCount | int | 当前用户对该视频累计投币数，0-2 |
| likeCount | int | 视频点赞总数 |
| coinCount | int | 视频投币总数 |
| favoriteCount | int | 视频收藏总数 |

**规则**

- 只允许查询 `status = 1` 的视频；
- 计数从 `video` 表读取，不回表统计关联表；
- 本接口**不增加播放量**。

**错误**

| HTTP | code | message | 场景 |
| --- | --- | --- | --- |
| 400 | 40002 | 参数类型不正确：id | id 不是数字 |
| 401 | 40100 | 请先登录 | 未登录 |
| 404 | 30001 | 视频不存在 | 视频查不到、已删除、未发布 |
| 500 | 50000 | 服务器开小差了，请稍后再试 | 服务端异常 |

---

## 6. 数据表

建表脚本：[`sql/interaction.sql`](../sql/interaction.sql)，已创建。

### `video_like` 点赞

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | BIGINT UNSIGNED | 主键，雪花 |
| user_id | BIGINT UNSIGNED | 点赞人 ID |
| video_id | BIGINT UNSIGNED | 视频 ID |
| create_time | DATETIME(3) | 创建时间 |

索引：`PRIMARY KEY (id)`、`UNIQUE KEY uk_user_video (user_id, video_id)`、`KEY idx_video (video_id)`

### `video_coin` 投币

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | BIGINT UNSIGNED | 主键，雪花 |
| user_id | BIGINT UNSIGNED | 投币人 ID |
| video_id | BIGINT UNSIGNED | 视频 ID |
| coin_count | TINYINT | 该用户对该视频累计投币数，1-2 |
| create_time | DATETIME(3) | 创建时间 |
| update_time | DATETIME(3) | 更新时间 |

索引：`PRIMARY KEY (id)`、`UNIQUE KEY uk_user_video (user_id, video_id)`、`KEY idx_video (video_id)`

### `video_favorite` 收藏

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | BIGINT UNSIGNED | 主键，雪花 |
| user_id | BIGINT UNSIGNED | 收藏人 ID |
| video_id | BIGINT UNSIGNED | 视频 ID |
| create_time | DATETIME(3) | 创建时间 |

索引：`PRIMARY KEY (id)`、`UNIQUE KEY uk_user_video (user_id, video_id)`、`KEY idx_video (video_id)`

**说明**

- 点赞、收藏用「有行即已互动」，取消时物理删除该行；
- 投币用 `coin_count` 记累计数量，不可取消，所以不做删除；
- 三张表都不需要逻辑删除字段；
- `video` 表的 `like_count`、`coin_count`、`favorite_count` 是**冗余计数**，与关联表同步更新，查询时直接读 `video` 表，不做 `COUNT(*)`。

---

## 7. 错误码

在 `ResultCode` 中追加互动域（3xxxx）：

| code | HTTP | message | 场景 |
| --- | --- | --- | --- |
| 30001 | 404 | 视频不存在 | id 查不到、已逻辑删除、或 `status != 1` |
| 30002 | 400 | 硬币余额不足 | 投币时 `user.coin < 本次投币数` |
| 30003 | 400 | 该视频投币数已达上限 | 每人每视频最多 2 枚 |

通用错误码沿用：`40000`、`40002`、`40100`、`50000`。

> `30001` 与视频模块的 `20002` 语义重叠（都是「视频不存在」）。本模块独立定义 `30001` 是为了不依赖视频域错误码的语义，实际返回时**统一用 30001**。这一点见 [9. 待确认](#9-待确认) 第 1 条。

---

## 8. 流程串联

```bash
BASE=http://localhost:8080
TOKEN=<登录后拿到的 token>
VID=<视频 id>

# 1. 查互动状态（进入视频页时调用一次）
curl -s "$BASE/videos/$VID/interaction" -H "satoken: $TOKEN"

# 2. 点赞
curl -s -X POST "$BASE/videos/$VID/like" -H "satoken: $TOKEN"

# 3. 投币（2 枚）
curl -s -X POST "$BASE/videos/$VID/coin" \
  -H "satoken: $TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"count": 2}'

# 4. 收藏
curl -s -X POST "$BASE/videos/$VID/favorite" -H "satoken: $TOKEN"

# 5. 三连完成后再查一次状态
curl -s "$BASE/videos/$VID/interaction" -H "satoken: $TOKEN"

# 6. 取消点赞
curl -s -X DELETE "$BASE/videos/$VID/like" -H "satoken: $TOKEN"
```

**验收顺序：**

1. `/interaction` 初始状态全为 `false`，计数与 `video` 表一致；
2. 点赞成功，`likeCount` +1；重复点赞 `likeCount` 不变；
3. 投币 2 枚成功，`remainCoin` 减少 2，`myCoinCount = 2`；再投返回 `30003`；
4. 收藏成功，`favoriteCount` +1；
5. 再次查询 `/interaction`，三个状态均为 `true`；
6. 取消点赞，`likeCount` -1，`liked` 变回 `false`；
7. 余额不足时投币返回 `30002`，余额不变。

---

## 9. 待确认

| # | 问题 | 当前处理方式 | 影响 |
| --- | --- | --- | --- |
| 1 | `30001` 与 `20002` 语义重叠 | 本模块统一用 `30001`，不改视频模块 | 前端需同时处理两个「视频不存在」码 |
| 2 | 硬币余额来源 | **不处理**。`user.coin` 注册时为 0，投币前需手工 `UPDATE user SET coin = 100` | 不影响接口实现，只影响手工验证 |
| 3 | `VideoDetailVO` 是否新增 `liked` / `coined` / `favorited` 字段 | 本次**不改**视频模块，前端改为调用 `/interaction` | 若后续要改，属视频模块变更 |
| 4 | 收藏夹分组 | 本次只做单一收藏，不做多收藏夹 | 若需要，`video_favorite` 要加 `folder_id` |
| 5 | 是否需要「我点赞/收藏过的视频列表」 | 本次**不做** | 若需要，需增加分页接口 |
| 6 | 互动是否需要埋点/操作日志 | 本次**不做** | — |

---

## 附录：与现有模块的关系

| 模块 | 关系 |
| --- | --- |
| `bilibili-video` | 提供 `video` 表与 `like_count`、`coin_count`、`favorite_count` 字段；本模块注入 `VideoMapper` 校验视频、更新计数 |
| `bilibili-user` | 提供 `user` 表与 `coin` 余额字段；本模块注入 `UserMapper` 扣余额 |
| `bilibili-danmaku` | 未实现，不在本模块范围 |
| `bilibili-comment` | 未实现，不在本模块范围 |
