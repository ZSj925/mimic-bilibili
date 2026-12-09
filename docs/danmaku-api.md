# 弹幕模块 API 文档（`bilibili-danmaku`）

> 实现状态：**未实现**
> 职责：弹幕拉取、发送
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
| 数据库表 | 无。`sql/` 只有 `user.sql`、`video.sql`，其中不含弹幕表 |
| 模块 | 无。父 `pom.xml` 的 `<modules>` 不含 `bilibili-danmaku` |
| 路由 | 无。全局 `@GetMapping` / `@PostMapping` 扫描结果中没有 `/danmaku` 相关路径 |

因此**没有任何弹幕接口可以记录**，本文档不编造方法、路径、参数或返回结构。

## 1. 已确认的既有约束

虽然模块未实现，但以下内容可以从现有代码确认，实现时必须遵守：

### 1.1 鉴权

`SaTokenConfig` 拦截 `/**`，只放行 `/auth/login`、`/auth/register`、`/auth/isLogin`、`/error`。
弹幕接口只要落在 `/videos/**` 或其他非白名单路径下，**自动需要登录**，无需额外配置。

### 1.2 计数字段已就位

`video` 表已有 `danmaku_count` 字段（`INT NOT NULL DEFAULT 0`），`VideoEntity` 已映射 `danmakuCount`。

`VideoCardVO` 与 `VideoDetailVO` **已经返回 `danmakuCount`**：

- 列表接口 `GET /videos` 的每条记录含 `danmakuCount`；
- 详情接口 `GET /videos/{id}` 含 `danmakuCount`。

当前因为没有弹幕写入，这两个字段**恒为 0**。

这意味着：弹幕模块实现后，**视频模块的接口契约无需改动**，只要保证发送弹幕时同步更新 `video.danmaku_count`。

### 1.3 错误码空间

`ResultCode` 中视频域已占用 `20001`（分区不存在）、`20002`（视频不存在）。
弹幕作为视频子资源，若要新增错误码，`20003` 及以后在当前代码中**未被占用**。

### 1.4 统一响应体

若实现，必须复用 `Result<T>`：

```json
{
  "code": 0,
  "message": "ok",
  "data": {},
  "timestamp": 1796725450792
}
```

异常统一抛 `BusinessException(ResultCode)`，由 `GlobalExceptionHandler` 转成对应 HTTP 状态。

## 2. 接口

**无。**

代码中不存在任何弹幕相关的请求方法、路径、参数、请求体、响应结构或错误码。

若后续实现，建议的接口形态（**仅为规划，尚未确定，不可作为契约使用**）见 [3. 待确认](#3-待确认)。

## 3. 待确认

以下内容**全部未确定**，需在实现前明确。列出是为了记录问题，不是既定契约。

| # | 问题 | 说明 |
| --- | --- | --- |
| 1 | 拉取弹幕与发送弹幕的路径 | 现有视频接口采用 `/videos`、`/videos/{id}` 风格，弹幕是否沿用 `/videos/{id}/danmaku` 未定 |
| 2 | 拉取接口是否需要分页或按时间片查询 | 弹幕量大时全量返回会拖慢播放器；是否需要 `start` / `end` 参数未定 |
| 3 | 拉取响应是否包含发送者信息 | 播放器渲染弹幕通常不需要昵称头像，但未确认 |
| 4 | 弹幕数据字段 | 视频内时间点、文本、颜色、类型（滚动/顶部/底部）等字段名与类型均未定 |
| 5 | 弹幕是否需要审核或敏感词过滤 | 现有视频投稿是直接发布，弹幕是否同样直接发布未定 |
| 6 | 是否允许删除自己的弹幕 | 未定 |
| 7 | 错误码归属 | 复用视频域 `20003`，还是另立弹幕域，未定 |
| 8 | 是否需要发送频率限制 | 未定 |
| 9 | 建表脚本归属 | 新建 `sql/danmaku.sql` 还是并入现有脚本，未定 |

---

## 附录：与现有模块的关系

| 模块 | 关系 |
| --- | --- |
| `bilibili-video` | 提供 `video` 表与 `danmaku_count` 字段；弹幕模块需校验视频存在且 `status = 1` |
| `bilibili-user` | 提供认证与 token，弹幕发送者 ID 从 token 取 |
| `bilibili-comment` | 同属视频子资源，均未实现 |
| `bilibili-interaction` | 点赞、投币，未实现 |
