# mimic-bilibili API 文档

> 项目：Spring Boot 3.5.13 + MyBatis-Plus 3.5.18 + Sa-Token 1.46.0，Maven 多模块
> 本文档**严格以现有代码实现为依据**编写，所有请求方法、路径、参数、字段名、类型、错误码均来自源码与实测。
> 标注 **待确认** 的内容表示代码中无法确认，未做任何推测性补充。

## 模块划分与实现状态

| 模块 | 职责 | 实现状态 | 文档 |
| --- | --- | --- | --- |
| `bilibili-video` | 分区、视频、文件上传 | **已实现** | [video-api.md](./video-api.md) |
| `bilibili-danmaku` | 弹幕拉取、发送 | **未实现**（代码中无任何对应类与表） | [danmaku-api.md](./danmaku-api.md) |
| `bilibili-comment` | 评论、回复 | **未实现**（代码中无任何对应类与表） | [comment-api.md](./comment-api.md) |
| `bilibili-interaction` | 点赞、投币 | **未实现**（代码中无任何对应类与表） | [interaction-api.md](./interaction-api.md) |

> `bilibili-user`（认证与用户资料）已实现，但不在本次四模块划分内，作为前置依赖在下方「认证」一节说明。

## 接口总表

### 认证（`bilibili-user`，已实现）

| 方法 | 路径 | 鉴权 | 说明 |
| --- | --- | --- | --- |
| POST | `/auth/register` | 否 | 注册 |
| POST | `/auth/login` | 否 | 登录，返回 token |
| POST | `/auth/logout` | 是 | 退出登录 |
| GET | `/auth/isLogin` | 否 | 查询登录状态 |
| GET | `/users/me` | 是 | 当前登录用户信息 |
| GET | `/users/{id}` | 是 | 按 ID 查用户公开资料 |

### 视频模块（`bilibili-video`，已实现）

| 方法 | 路径 | 鉴权 | 职责 | 说明 |
| --- | --- | --- | --- | --- |
| GET | `/categories` | 是 | 分区 | 两级分区树 |
| POST | `/upload?type=cover` | 是 | 文件上传 | 上传封面 |
| POST | `/upload?type=video` | 是 | 文件上传 | 上传视频 |
| POST | `/videos` | 是 | 视频 | 投稿 |
| GET | `/videos` | 是 | 视频 | 视频列表（分页） |
| GET | `/videos/{id}` | 是 | 视频 | 视频详情，播放量 +1 |

### 弹幕 / 评论 / 互动（未实现）

| 模块 | 接口 |
| --- | --- |
| 弹幕 | 无。代码中不存在弹幕相关 Controller / Service / Mapper / Entity，数据库中也没有弹幕表。 |
| 评论 | 无。代码中不存在评论相关 Controller / Service / Mapper / Entity，数据库中也没有评论表。 |
| 互动 | 无。代码中不存在点赞、投币相关 Controller / Service / Mapper / Entity，数据库中也没有对应表。 |

---

## 公共约定

### 基础信息

| 项 | 值 | 依据 |
| --- | --- | --- |
| Base URL | `http://localhost:8080` | `application.yaml` 的 `server.port` |
| 请求/响应编码 | `UTF-8` | Spring Boot 默认 |
| JSON 请求体 | `Content-Type: application/json` | 各 Controller 的 `@RequestBody` |
| 上传请求体 | `Content-Type: multipart/form-data` | `UploadController` 的 `MultipartFile` |
| 认证方式 | 请求头 `satoken: <token>` | `application.yaml` 的 `sa-token.token-name` |
| token 有效期 | 2592000 秒（30 天） | `application.yaml` 的 `sa-token.timeout` |
| 登录并发策略 | 允许同一账号多地同时登录，每个登录新建 token | `sa-token.is-concurrent: true`、`is-share: false` |

### 鉴权规则

拦截器 `SaTokenConfig` 注册如下：

```java
registry.addInterceptor(new SaInterceptor(handle -> StpUtil.checkLogin()))
        .addPathPatterns("/**")
        .excludePathPatterns("/auth/login", "/auth/register", "/auth/isLogin", "/error")
        .order(1);
```

即：**除 `/auth/login`、`/auth/register`、`/auth/isLogin`、`/error` 外，所有接口都必须携带有效 token**，否则返回 `401 / 40100`。

### 统一响应体

所有接口返回 `Result<T>`：

```json
{
  "code": 0,
  "message": "ok",
  "data": {},
  "timestamp": 1796725450792
}
```

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| code | int | 0 成功；非 0 失败。**注意：存在 `-1` 这个非标准失败码**，见下方说明 |
| message | string | 提示信息 |
| data | any | 业务数据，无数据时为 `null` |
| timestamp | long | 服务端毫秒时间戳 |

**`code = -1` 说明**：`Result.fail(String message)` 固定返回 `code = -1`。当前只有登录失败分支使用它（见 [认证 · 登录](#登录)）。

### 分页响应

分页接口返回 `PageVO<T>`：

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "records": [],
    "total": 0,
    "page": 1,
    "size": 10,
    "pages": 0
  },
  "timestamp": 1796725404935
}
```

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| records | array | 当前页数据 |
| total | long | 总条数 |
| page | long | 当前页码，从 1 开始 |
| size | long | 每页条数 |
| pages | long | 总页数，`size > 0 ? (total + size - 1) / size : 0` |

### HTTP 状态码与业务码

`GlobalExceptionHandler` 会把 `ResultCode` 里定义的 `httpStatus` 真正写到 HTTP 响应上，响应体仍是 `Result`。

**已定义的错误码（`ResultCode` 全部枚举值）**

| code | HTTP | message | 是否实际触发 |
| --- | --- | --- | --- |
| 0 | 200 | ok | 是 |
| 10001 | 409 | 用户名已被占用 | 是（注册重名） |
| 10002 | 404 | 用户不存在 | 是（查用户） |
| 10003 | 401 | 用户名或密码错误 | **否**，见下方说明 |
| 10004 | 403 | 账号已被封禁 | **否**，见下方说明 |
| 20001 | 404 | 分区不存在 | 是（投稿） |
| 20002 | 404 | 视频不存在 | 是（详情） |
| 40000 | 400 | 请求参数不合法 | 是 |
| 40001 | 400 | 缺少必要参数 | 是（上传缺 type） |
| 40002 | 400 | 参数类型不正确 | 是（路径参数类型错） |
| 40003 | 400 | 请求体格式错误 | 是（JSON 语法错误） |
| 40100 | 401 | 请先登录 | 是 |
| 40300 | 403 | 没有权限执行该操作 | 已定义，当前无接口使用 |
| 40301 | 403 | 账号已被封禁 | 已定义，当前无接口使用 |
| 40400 | 404 | 请求的资源不存在 | 已定义，当前无接口使用 |
| 40500 | 405 | 请求方法不支持 | 已定义，当前无接口使用 |
| 40600 | 406 | 无法返回客户端接受的格式 | 已定义，当前无接口使用 |
| 40900 | 409 | 数据已存在，请勿重复提交 | 是（注册并发冲突兜底） |
| 40901 | 409 | 数据不完整或违反约束 | 已定义，当前无接口使用 |
| 41300 | 413 | 上传内容过大 | 是（上传超限） |
| 41500 | 415 | 不支持的 Content-Type | 是（上传类型不符） |
| 50000 | 500 | 服务器开小差了，请稍后再试 | 是（兜底异常） |
| 50300 | 503 | 系统繁忙，请稍后重试 | 已定义，当前无接口使用 |

**`10003` / `10004` 未实际触发**：`UserServiceImpl.login` 失败时用的是 `Result.fail("用户名或密码错误")` / `Result.fail("账号已被封禁")`，返回 `code = -1` 且 **HTTP 200**，而不是 10003 / 10004。这是当前实现的实际行为，本文档按实际行为描述。

### 全局异常映射

| 异常 | 返回 |
| --- | --- |
| `NotLoginException` | 401 / 40100 |
| `BusinessException` | 使用异常携带的 `ResultCode` 及其 HTTP 状态 |
| `MethodArgumentNotValidException`（`@Valid` 失败） | 400 / 40000，`message` 取第一条字段错误 |
| `MissingServletRequestParameterException` | 400 / 40001，`message` = `缺少必要参数：<参数名>` |
| `MissingServletRequestPartException` / `MultipartException` | 400 / 40000，`message` = `没有文件，请用 form-data 上传 file 字段` |
| `MethodArgumentTypeMismatchException` | 400 / 40002，`message` = `参数类型不正确：<参数名>` |
| `HttpMessageNotReadableException` | 400 / 40003 |
| `MaxUploadSizeExceededException` | 413 / 41300 |
| 其他 `Exception` | 500 / 50000（服务端记日志，不返回堆栈） |

### ID 与时间

**雪花 ID 序列化为字符串**（通过 `@JsonSerialize(using = ToStringSerializer.class)`），避免超出 JS 安全整数范围 `2^53-1` 丢精度。已确认的字段：

| 类 | 字段 | 序列化结果 |
| --- | --- | --- |
| `VideoCardVO` | `id` | 字符串 |
| `VideoDetailVO` | `id` | 字符串 |
| `VideoIdVO` | `id` | 字符串 |
| `UserBriefVO` | `id` | 字符串 |
| `UserVO` | `id` | 字符串 |
| `RegisterVO` | `id` | **数字**（未加序列化器，见待确认） |

**分区 ID 是人工指定的小整数**，用 number 返回。

**时间格式**：`LocalDateTime` 字段统一 `@JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")`。

### 数据表

已存在的表（`sql/user.sql`、`sql/video.sql`）：

| 表 | 说明 |
| --- | --- |
| `user` | 用户 |
| `category` | 分区，两级结构，`parent_id = 0` 为一级 |
| `video` | 视频，含 `danmaku_count`、`comment_count`、`like_count`、`coin_count`、`favorite_count` 冗余计数字段 |

弹幕、评论、点赞、投币的**表均不存在**。

---

## 认证（`bilibili-user`，已实现）

> 不属于本次四模块划分，但全链路依赖它获取 token，故在此说明。

### 注册

`POST /auth/register`　无需登录

**请求体（`RegisterDTO`）**

| 字段 | 类型 | 必填 | 校验规则 |
| --- | --- | --- | --- |
| username | string | 是 | `@NotBlank`，长度 4-32，正则 `^[a-zA-Z0-9_]+$` |
| password | string | 是 | `@NotBlank`，长度 6-32 |
| confirmPassword | string | 是 | `@NotBlank`，且必须与 `password` 相等（`@AssertTrue` 校验） |
| nickname | string | 是 | `@NotBlank`，最长 32 |
| gender | int | 否 | `@Min(0)` `@Max(2)` |

**请求示例**

```json
{
  "username": "doc_test_01",
  "password": "test123456",
  "confirmPassword": "test123456",
  "nickname": "文档测试",
  "gender": 1
}
```

**成功响应** `200`

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "id": 2130246798290190337,
    "username": "doc_test_01",
    "nickname": "文档测试",
    "token": "d3a3efac-cb86-4557-b14d-2a76abf2586c"
  },
  "timestamp": 1796725389456
}
```

**响应字段（`RegisterVO`）**

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | number | 用户 ID。**当前序列化为数字**，见 [待确认](#待确认) |
| username | string | 登录名 |
| nickname | string | 昵称 |
| token | string | 登录 token，可直接放入请求头 `satoken` |

注册成功后自动建立登录态，`token` 立即可用。

**错误**

| HTTP | code | message | 场景 |
| --- | --- | --- | --- |
| 400 | 40000 | 具体字段提示 | 参数校验失败，如「用户名只能包含字母、数字、下划线」「两次输入的密码不一致」 |
| 400 | 40003 | 请求体格式错误 | JSON 语法错误 |
| 409 | 10001 | 用户名已被占用 | 用户名已存在 |
| 409 | 40900 | 数据已存在，请勿重复提交 | 并发注册触发唯一索引 |
| 500 | 50000 | 服务器开小差了，请稍后再试 | 服务端异常 |

### 登录

`POST /auth/login`　无需登录

**请求体（`LoginDTO`）**

| 字段 | 类型 | 必填 | 校验规则 |
| --- | --- | --- | --- |
| username | string | 是 | `@NotBlank` |
| password | string | 是 | `@NotBlank` |

**请求示例**

```json
{
  "username": "doc_test_01",
  "password": "test123456"
}
```

**成功响应** `200`

```json
{
  "code": 0,
  "message": "ok",
  "data": "9a7f8fae-f32b-44c2-b6d7-1419f0a6ad50",
  "timestamp": 1796725389682
}
```

`data` 就是 token 字符串本身。

**错误**

| HTTP | code | message | 场景 |
| --- | --- | --- | --- |
| 400 | 40000 | 用户名不能为空 / 密码不能为空 | 字段为空 |
| 400 | 40003 | 请求体格式错误 | JSON 语法错误 |
| **200** | **-1** | 用户名或密码错误 | 用户不存在**或**密码错误（合并提示，防用户名枚举） |
| **200** | **-1** | 账号已被封禁 | `user.status = 0` |
| 500 | 50000 | 服务器开小差了，请稍后再试 | 服务端异常 |

> **注意**：登录失败返回的是 **HTTP 200 + `code = -1`**，不是 401。前端不能只靠 HTTP 状态判断登录失败。

### 退出登录

`POST /auth/logout`　需要登录

**请求参数**：无

**成功响应** `200`

```json
{
  "code": 0,
  "message": "ok",
  "data": null,
  "timestamp": 1796725397165
}
```

**错误**

| HTTP | code | 场景 |
| --- | --- | --- |
| 401 | 40100 | 未登录或 token 已失效 |

退出后原 token 立即失效，再次访问受保护接口返回 401 / 40100（已实测）。

### 查询登录状态

`GET /auth/isLogin`　无需登录

**请求参数**：无

**成功响应** `200`

```json
{
  "code": 0,
  "message": "ok",
  "data": false,
  "timestamp": 1796725084099
}
```

`data` 为 boolean。未登录返回 `false`，**不返回 401**。

### 获取当前登录用户

`GET /users/me`　需要登录

**请求参数**：无

**成功响应** `200`

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "id": "2130246798290190337",
    "nickname": "文档测试",
    "avatar": "",
    "signature": "",
    "gender": 1,
    "level": 0,
    "coin": 100,
    "createTime": "2026-12-08 18:23:09"
  },
  "timestamp": 1796725397108
}
```

**响应字段（`UserMeVO`）**

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | string | 用户 ID |
| nickname | string | 昵称 |
| avatar | string | 头像 URL，未设置为空串 |
| signature | string | 个性签名，未设置为空串 |
| gender | int | 0 保密 / 1 男 / 2 女 |
| level | int | 等级，注册时为 0 |
| coin | int | 硬币余额，投币前用它判断是否够用 |
| createTime | string | 注册时间，`yyyy-MM-dd HH:mm:ss` |

> 该接口返回 `UserMeVO`（含 `coin`）；`GET /users/{id}` 返回 `UserVO`（不含 `coin`），避免泄露他人余额。

**错误**

| HTTP | code | 场景 |
| --- | --- | --- |
| 401 | 40100 | 未登录 |
| 404 | 10002 | 用户不存在（token 对应用户已被删除） |
| 500 | 50000 | 服务端异常 |

### 获取指定用户

`GET /users/{id}`　需要登录

**路径参数**

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | long | 是 | 用户 ID |

**成功响应** `200`：`data` 结构同 `UserVO`。

**错误**

| HTTP | code | message | 场景 |
| --- | --- | --- | --- |
| 400 | 40002 | 参数类型不正确：id | `id` 不是数字（已实测） |
| 401 | 40100 | 请先登录 | 未登录 |
| 404 | 10002 | 用户不存在 | ID 查不到 |
| 500 | 50000 | 服务器开小差了，请稍后再试 | 服务端异常 |

---

## 待确认

以下内容在代码中**无法确认或存在实现不一致**，未在文档中作为既定契约描述：

| # | 问题 | 现状 |
| --- | --- | --- |
| 1 | ~~`RegisterVO.id` 序列化为数字~~ | **已修复**：已加 `@JsonSerialize(ToStringSerializer.class)`，统一返回字符串 |
| 2 | ~~登录失败返回 `code = -1` + HTTP 200~~ | **已修复**：改为抛 `BusinessException`，返回 401/10003 与 403/10004 |
| 3 | `GET /videos` 的 `size` 上限为 50（DTO `@Max(50)`），而 `PaginationInnerInterceptor` 的 `maxLimit` 为 500 | 实际生效的是 DTO 的 50 |
| 4 | 弹幕、评论、点赞、投币模块的接口契约 | 代码与数据库均不存在，见各模块文档的待确认清单 |

---

## 相关文件

| 文件 | 说明 |
| --- | --- |
| [`sql/user.sql`](../sql/user.sql) | 用户表建表脚本 |
| [`sql/video.sql`](../sql/video.sql) | 分区、视频表建表脚本 + 分区种子数据 |
| `bilibili-common` | `Result`、`ResultCode`、`PageVO`、`BusinessException` |
| `bilibili-framework` | Sa-Token 拦截器、全局异常处理、MyBatis-Plus 分页、OSS 配置与 `OssUtil` |
