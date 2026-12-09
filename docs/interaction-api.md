# 互动模块 API 文档（`bilibili-interaction`）

> 实现状态：**未实现**
> 职责：点赞、投币
> 公共约定见 [README.md](./README.md)。

## 目录

- [0. 当前实现状态](#0-当前实现状态)
- [1. 已确认的既有约束](#1-已确认的既有约束)
- [2. 接口](#2-接口)
- [3. 待确认](#3-待确认)

---

## 0. 当前实现状态

**本模块在代码中完全不存在。** 逐项核对结果：

| 检查项 | 结果 |
| --- | --- |
| Controller | 无。全部 Controller 只有 `AuthController`、`UserController`、`VideoController`、`UploadController` |
| Service / ServiceImpl | 无 |
| Mapper | 无（只有 `UserMapper`、`CategoryMapper`、`VideoMapper`） |
| Entity | 无 |
| 数据库表 | 无。`sql/` 只有 `user.sql`、`video.sql`，不含点赞表、投币表 |
| 模块 | 无。父 `pom.xml` 的 `<modules>` 不含 `bilibili-interaction` |
| 路由 | 无。全局 `@GetMapping` / `@PostMapping` 扫描结果中没有 `/like`、`/coin` 相关路径 |

因此**没有任何点赞或投币接口可以记录**，本文档不编造方法、路径、参数或返回结构。

## 1. 已确认的既有约束

### 1.1 鉴权

`SaTokenConfig` 拦截 `/**`，只放行 `/auth/login`、`/auth/register`、`/auth/isLogin`、`/error`。
点赞、投币接口只要落在非白名单路径下，**自动需要登录**。

### 1.2 计数字段已就位

`video` 表已有两个相关字段：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `like_count` | INT NOT NULL DEFAULT 0 | 点赞数 |
| `coin_count` | INT NOT NULL DEFAULT 0 | 投币数 |

`VideoEntity` 已映射 `likeCount`、`coinCount`。

`VideoDetailVO` **已经返回** `likeCount` 和 `coinCount`（`GET /videos/{id}`），当前因为无写入，**恒为 0**。

`VideoCardVO`（列表接口）**不返回**这两个字段。

这意味着：互动模块实现后，**视频模块接口契约无需改动**，只要保证点赞、投币时同步更新 `video.like_count` / `video.coin_count`。

### 1.3 硬币余额字段已就位

`user` 表已有 `coin` 字段（`INT NOT NULL DEFAULT 0 COMMENT '硬币余额'`）。

**但注册时不赠送硬币**：`UserServiceImpl.register` 中显式 `user.setCoin(0)`。

因此若不额外充值或调整注册逻辑，**任何投币操作都会因余额为 0 而失败**。详见 [3. 待确认](#3-待确认) 第 1 条。

### 1.4 错误码空间

`ResultCode` 中互动域（3xxxx）**完全未被占用**，可自由分配。

当前 `ResultCode` 已定义的全部错误码见 [README.md](./README.md) 的「HTTP 状态码与业务码」一节。

### 1.5 统一响应体

必须复用 `Result<T>`，异常统一抛 `BusinessException(ResultCode)`。

## 2. 接口

**无。**

代码中不存在任何点赞、投币相关的请求方法、路径、参数、请求体、响应结构或错误码。

## 3. 待确认

以下内容**全部未确定**，需在实现前明确。列出是为了记录问题，不是既定契约。

| # | 问题 | 说明 |
| --- | --- | --- |
| 1 | **硬币余额来源** | `user.coin` 默认 0 且注册不赠送，投币功能当前无法跑通。需确认：注册时赠送固定数量、另开充值接口，还是其他方案 |
| 2 | 点赞与投币的路径 | 是否采用 `/videos/{id}/like`、`/videos/{id}/coin` 未定 |
| 3 | 点赞是否可取消 | 若可取消，需定义 `DELETE` 方法与取消后的计数行为 |
| 4 | 投币是否可撤销 | 未定 |
| 5 | 每人每个视频最多投几枚 | 未定，也未确认是否需要累计数量 |
| 6 | 投币数量是否由客户端指定 | 未定 |
| 7 | 是否允许作者给自己点赞 / 投币 | 未定 |
| 8 | 是否需要「查询当前用户对该视频的互动状态」接口 | 若需要，`VideoDetailVO` 是否同步新增 `liked` / `coined` 字段也未定 |
| 9 | 点赞、投币的幂等语义 | 重复调用是幂等返回成功，还是报错，未定 |
| 10 | 关联表设计 | 是否需要 `video_like`、`video_coin` 等关联表，唯一索引如何建，未定 |
| 11 | 错误码分配 | 3xxxx 域尚未使用，具体分配未定 |
| 12 | 建表脚本归属 | 新建 `sql/interaction.sql` 还是并入现有脚本，未定 |

---

## 附录：与现有模块的关系

| 模块 | 关系 |
| --- | --- |
| `bilibili-video` | 提供 `video` 表与 `like_count`、`coin_count` 字段；互动模块需校验视频存在且 `status = 1` |
| `bilibili-user` | 提供认证与 token；投币需读写 `user.coin` 余额 |
| `bilibili-danmaku` | 同属视频子资源，均未实现 |
| `bilibili-comment` | 同属视频子资源，均未实现 |
