# 评论模块 API 文档（`bilibili-comment`）

> 实现状态：**未实现**
> 职责：评论、回复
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
| 数据库表 | 无。`sql/` 只有 `user.sql`、`video.sql`，其中不含评论表 |
| 模块 | 无。父 `pom.xml` 的 `<modules>` 不含 `bilibili-comment` |
| 路由 | 无。全局 `@GetMapping` / `@PostMapping` 扫描结果中没有 `/comments` 相关路径 |

因此**没有任何评论接口可以记录**，本文档不编造方法、路径、参数或返回结构。

## 1. 已确认的既有约束

### 1.1 鉴权

`SaTokenConfig` 拦截 `/**`，只放行 `/auth/login`、`/auth/register`、`/auth/isLogin`、`/error`。
评论接口只要落在非白名单路径下，**自动需要登录**。

### 1.2 计数字段已就位

`video` 表已有 `comment_count` 字段（`INT NOT NULL DEFAULT 0`），`VideoEntity` 已映射 `commentCount`。

`VideoDetailVO` **已经返回 `commentCount`**（`GET /videos/{id}`），当前因为没有评论写入，**恒为 0**。

`VideoCardVO`（列表接口）**不返回** `commentCount`，只返回 `danmakuCount`。

这意味着：评论模块实现后，**视频模块接口契约无需改动**，只要保证发表评论时同步更新 `video.comment_count`。

### 1.3 错误码空间

`ResultCode` 中视频域已占用 `20001`、`20002`；`20003` 及以后未被占用。

### 1.4 分页结构

若评论列表需要分页，必须复用现有 `PageVO<T>`：

```json
{
  "records": [],
  "total": 0,
  "page": 1,
  "size": 10,
  "pages": 0
}
```

字段名为 `records` / `total` / `page` / `size` / `pages`，`pages` 计算方式为 `size > 0 ? (total + size - 1) / size : 0`。

### 1.5 统一响应体

必须复用 `Result<T>`，异常统一抛 `BusinessException(ResultCode)`。

## 2. 接口

**无。**

代码中不存在任何评论相关的请求方法、路径、参数、请求体、响应结构或错误码。

## 3. 待确认

以下内容**全部未确定**，需在实现前明确。列出是为了记录问题，不是既定契约。

| # | 问题 | 说明 |
| --- | --- | --- |
| 1 | 评论列表与发表评论的路径 | 是否沿用 `/videos/{id}/comments` 未定 |
| 2 | 回复如何建模 | 两级（一级评论 + 回复）还是无限层级，未定 |
| 3 | 回复是否单独接口 | 复用发表评论接口加 `parentId`，还是独立接口，未定 |
| 4 | 评论列表是否内联返回回复 | 若内联，内联几条、是否可配置，未定 |
| 5 | 评论数据字段 | 内容、父评论、被回复用户、点赞数等字段名与类型均未定 |
| 6 | 评论是否支持删除 / 编辑 | 未定 |
| 7 | 评论点赞是否属于本模块 | 现有 `video` 表无评论点赞相关字段，若需要需新建表 |
| 8 | 评论是否需要审核或敏感词过滤 | 现有视频投稿直接发布，评论是否同样直接发布未定 |
| 9 | 错误码归属 | 复用视频域 `20004` 等，还是另立评论域，未定 |
| 10 | 建表脚本归属 | 新建 `sql/comment.sql` 还是并入现有脚本，未定 |

---

## 附录：与现有模块的关系

| 模块 | 关系 |
| --- | --- |
| `bilibili-video` | 提供 `video` 表与 `comment_count` 字段；评论模块需校验视频存在且 `status = 1` |
| `bilibili-user` | 提供认证与 token，评论者 ID 从 token 取；作者信息可批量查 `user` 表 |
| `bilibili-danmaku` | 同属视频子资源，均未实现 |
| `bilibili-interaction` | 点赞、投币，未实现 |
