# 用户模块 API 文档（MVP v0.1）

> 范围：只覆盖「注册 → 投稿 → 看视频 → 发弹幕 → 评论 → 点赞投币」这条链路真正需要的用户接口。
> 模块边界：user 只负责认证和资料；video 负责投稿/详情；danmaku、comment、interaction 各自独立。单体应用同库，模块之间直接注入 Mapper/Service，不互相发 HTTP 请求。

## 目录

- [0. 接口范围](#0-接口范围)
- [1. 通用约定](#1-通用约定)
- [2. 认证接口（已实现）](#2-认证接口已实现)
- [3. 用户接口（本次开发）](#3-用户接口本次开发)
- [4. 流程串联](#4-流程串联)
- [5. 实现清单](#5-实现清单)
- [6. 这一轮明确不做](#6-这一轮明确不做)

---

## 0. 接口范围

| 模块 | 方法 | 路径 | 需要登录 | 状态 |
| --- | --- | --- | --- | --- |
| 认证 | POST | `/auth/register` | 否 | 已实现 |
| 认证 | POST | `/auth/login` | 否 | 已实现 |
| 认证 | POST | `/auth/logout` | 是 | 已实现 |
| 认证 | GET | `/auth/isLogin` | 否 | 已实现 |
| 用户 | GET | `/users/me` | 是 | **本次开发** |
| 用户 | GET | `/users/{id}` | 是 | **本次开发** |

**为什么只加两个接口：**

- 投稿、发弹幕、评论、点赞投币都只需要从 token 里拿 `userId`，不需要调用户接口；
- 视频详情、评论列表、弹幕列表由各自模块联表返回作者/发送者摘要，不走 HTTP 调用户模块；
- 真正需要用户接口的只有两处：**查看自己的信息**（个人中心、投币前看余额）和**查看他人主页**（视频作者、评论者头像点进去）。

---

## 1. 通用约定

### 1.1 基础信息

- Base URL：`http://localhost:8080`
- 请求/响应编码：`UTF-8`
- 请求体：`Content-Type: application/json`
- 认证方式：请求头 `satoken: <token>`（Sa-Token 默认 token 名）
- token 来源：注册或登录成功后返回，有效期 30 天

### 1.2 统一响应体

```json
{
  "code": 0,
  "message": "ok",
  "data": {},
  "timestamp": 1764590000000
}
```

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| code | int | 0 成功，非 0 失败 |
| message | string | 提示信息 |
| data | any | 业务数据，无数据时为 `null` |
| timestamp | long | 服务端毫秒时间戳 |

HTTP 状态码与 `code` 对应关系见 1.3。**两者都要判断**：前端拦截器按 HTTP 状态处理登录失效，业务提示读 `message`。

### 1.3 错误码

| code | HTTP | message | 触发场景 |
| --- | --- | --- | --- |
| 0 | 200 | ok | 成功 |
| 40000 | 400 | 请求参数不合法 | 校验失败 |
| 40002 | 400 | 参数类型不正确 | 路径/查询参数类型错 |
| 40100 | 401 | 请先登录 | 未带 token 或 token 失效 |
| 40301 | 403 | 账号已被封禁 | 通用封禁 |
| 10001 | 409 | 用户名已被占用 | 注册重名 |
| 10002 | 404 | 用户不存在 | id 查不到或被逻辑删除 |
| 10003 | 401 | 用户名或密码错误 | 登录失败 |
| 10004 | 403 | 账号已被封禁 | 登录时 status=0 |
| 50000 | 500 | 服务器开小差了，请稍后再试 | 未捕获异常 |

### 1.4 ID 与时间

- **所有雪花 ID 一律用字符串返回**。`1900534264412372993` 超过 JS 的安全整数范围（`2^53-1`），用 number 会丢精度。
- 时间格式：`LocalDateTime` 用 `yyyy-MM-dd HH:mm:ss`，`LocalDate` 用 `yyyy-MM-dd`。

---

## 2. 认证接口（已实现）

### 2.1 注册

`POST /auth/register`　无需登录

**请求体**

| 字段 | 类型 | 必填 | 约束 | 说明 |
| --- | --- | --- | --- | --- |
| username | string | 是 | 4-32 位，`^[a-zA-Z0-9_]+$` | 登录名，唯一 |
| password | string | 是 | 6-32 位 | 明文密码，服务端 BCrypt |
| confirmPassword | string | 是 | 与 password 一致 | 确认密码 |
| nickname | string | 是 | ≤ 32 位 | 昵称 |
| gender | int | 否 | 0/1/2 | 默认 0 保密 |

**请求示例**

```json
{
  "username": "api_test_01",
  "password": "test123456",
  "confirmPassword": "test123456",
  "nickname": "接口测试",
  "gender": 0
}
```

**成功响应** `200`

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "id": "1912345678901234567",
    "username": "api_test_01",
    "nickname": "接口测试",
    "token": "6f1c2b9e-..."
  },
  "timestamp": 1764590000000
}
```

注册成功即登录，`token` 直接可用。

**失败**

| HTTP | code | 场景 |
| --- | --- | --- |
| 400 | 40000 | 参数校验失败，message 为具体字段提示 |
| 409 | 10001 | 用户名已被占用（并发冲突也建议统一返回这个） |
| 500 | 50000 | 服务端异常 |

### 2.2 登录

`POST /auth/login`　无需登录

**请求体**

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| username | string | 是 | 登录名 |
| password | string | 是 | 明文密码 |

```json
{
  "username": "api_test_01",
  "password": "test123456"
}
```

**成功响应** `200`

```json
{
  "code": 0,
  "message": "ok",
  "data": "6f1c2b9e-...",
  "timestamp": 1764590000000
}
```

`data` 就是 token 字符串。

**失败**

| HTTP | code | 场景 |
| --- | --- | --- |
| 400 | 40000 | 用户名或密码为空 |
| 401 | 10003 | 用户名不存在或密码错误（合并提示，防枚举） |
| 403 | 10004 | 账号已被封禁 |
| 500 | 50000 | 服务端异常 |

> 前端注意：登录失败是 401，全局 401 拦截器要**排除 `/auth/login`**，否则输错密码会被当成登录态失效跳走。

### 2.3 退出登录

`POST /auth/logout`　需要登录

**请求头**：`satoken: <token>`

**成功响应** `200`

```json
{
  "code": 0,
  "message": "ok",
  "data": null,
  "timestamp": 1764590000000
}
```

**失败**：401 / 40100（未登录或 token 已失效）

### 2.4 查询登录状态

`GET /auth/isLogin`　无需登录

**成功响应** `200`

```json
{
  "code": 0,
  "message": "ok",
  "data": true,
  "timestamp": 1764590000000
}
```

未登录返回 `data: false`，不是 401。

---

## 3. 用户接口（本次开发）

### 3.1 获取当前登录用户

`GET /users/me`　需要登录

用于：个人中心、投币前展示硬币余额、刷新页面后恢复用户信息。

**请求参数**：无

**成功响应** `200`

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "id": "1900534264412372993",
    "username": "akira_0721",
    "nickname": "星野アキラ",
    "avatar": "https://api.dicebear.com/7.x/adventurer/png?seed=akira0721",
    "signature": "二次元浓度超标，喜欢深夜追番。",
    "gender": 2,
    "birthday": "2001-07-21",
    "level": 6,
    "coin": 1288,
    "createTime": "2025-03-14 21:07:33"
  },
  "timestamp": 1764590000000
}
```

**字段说明（`UserMeVO`）**

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | string | 用户 ID |
| username | string | 登录名 |
| nickname | string | 昵称 |
| avatar | string | 头像 URL，可能为空串 |
| signature | string | 签名，可能为空串 |
| gender | int | 0 保密 / 1 男 / 2 女 |
| birthday | string \| null | `yyyy-MM-dd`，未设置为 null |
| level | int | 0-6 |
| coin | int | 硬币余额，投币模块依赖此字段 |
| createTime | string | 注册时间 |

**失败**

| HTTP | code | 场景 |
| --- | --- | --- |
| 401 | 40100 | 未登录 |
| 404 | 10002 | token 对应的用户已被删除 |
| 500 | 50000 | 服务端异常 |

**实现要点**

- 用户 ID 从 token 取：`StpUtil.getLoginIdAsLong()`，不要从请求参数拿。
- 查询用 `userMapper.selectById(userId)`，逻辑删除条件自动追加。
- 查不到时 `throw new BusinessException(ResultCode.USER_NOT_FOUND)`。

### 3.2 获取他人主页

`GET /users/{id}`　需要登录

用于：视频作者头像、评论/弹幕发送者主页。

**路径参数**

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | long | 是 | 用户 ID（URL 里是数字字符串） |

**成功响应** `200`

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "id": "1900534264412372993",
    "nickname": "星野アキラ",
    "avatar": "https://api.dicebear.com/7.x/adventurer/png?seed=akira0721",
    "signature": "二次元浓度超标，喜欢深夜追番。",
    "gender": 2,
    "level": 6,
    "createTime": "2025-03-14 21:07:33"
  },
  "timestamp": 1764590000000
}
```

**字段说明（`UserVO`）**

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | string | 用户 ID |
| nickname | string | 昵称 |
| avatar | string | 头像 URL |
| signature | string | 签名 |
| gender | int | 0/1/2 |
| level | int | 0-6 |
| createTime | string | 注册时间 |

公开接口**不返回** `username`、`birthday`、`coin`、`status`、`deleted`。

**失败**

| HTTP | code | 场景 |
| --- | --- | --- |
| 400 | 40002 | id 不是数字 |
| 401 | 40100 | 未登录 |
| 404 | 10002 | 用户不存在或已删除 |
| 500 | 50000 | 服务端异常 |

**实现要点**

- `@GetMapping("/me")` 与 `@GetMapping("/{id}")` 同时存在时，Spring 的 PathPattern 会优先匹配字面量 `/me`，不会被 `{id}` 抢走；不要把 `id` 定义成 `String` 再手动转换，交给 `Long` 转换失败返回 40002 即可。
- 封禁用户的主页仍然可以查看，只是不能登录；`status` 不对外暴露。

---

## 4. 流程串联

| 步骤 | 前端动作 | 后端接口 | 模块 | 状态 |
| --- | --- | --- | --- | --- |
| 1 | 注册 | `POST /auth/register` | user | 已有 |
| 2 | 登录 | `POST /auth/login` | user | 已有 |
| 3 | 刷新后恢复登录态 | `GET /auth/isLogin` + `GET /users/me` | user | 已有 + 本次 |
| 4 | 个人中心看硬币 | `GET /users/me` | user | 本次 |
| 5 | 投稿 | `POST /videos` | video | 后续 |
| 6 | 看视频 | `GET /videos/{id}` | video | 后续 |
| 7 | 点作者头像 | `GET /users/{id}` | user | 本次 |
| 8 | 发弹幕 | `POST /videos/{id}/danmaku` | danmaku | 后续 |
| 9 | 评论 | `POST /videos/{id}/comments` | comment | 后续 |
| 10 | 点赞 / 投币 | `POST /videos/{id}/like`、`/coin` | interaction | 后续 |

**冒烟脚本**

```bash
BASE=http://localhost:8080

# 注册
curl -s -X POST "$BASE/auth/register" \
  -H 'Content-Type: application/json' \
  -d '{"username":"api_test_01","password":"test123456","confirmPassword":"test123456","nickname":"接口测试","gender":0}'

# 登录取 token（需要 jq；没有就手动复制 data）
TOKEN=$(curl -s -X POST "$BASE/auth/login" \
  -H 'Content-Type: application/json' \
  -d '{"username":"api_test_01","password":"test123456"}' | jq -r '.data')

# 我的信息
curl -s "$BASE/users/me" -H "satoken: $TOKEN"

# 他人主页
curl -s "$BASE/users/1900534264412372993" -H "satoken: $TOKEN"

# 退出
curl -s -X POST "$BASE/auth/logout" -H "satoken: $TOKEN"
```

---

## 5. 实现清单

### 5.1 要改的文件

| 文件 | 改动 |
| --- | --- |
| `UserController` | 删掉 `GET /users` 空实现，加 `/me`、`/{id}` |
| `UserService` / `UserServiceImpl` | 加 `getMe()`、`getById(Long id)` |
| `pojo/vo` | 新增 `UserVO`、`UserMeVO` |
| `framework/config` | 新增 Jackson 配置：`Long → String` |
| `GlobalExceptionHandler` | **必须先补 `BusinessException` 处理**，否则新接口抛异常会变 500 |
| `UserServiceImpl.login` | 失败分支从 `Result.fail(...)` 改为 `throw new BusinessException(...)`，否则文档里的 10003/10004 不会出现 |

### 5.2 关键点

- **Long 转 String**（只影响包装类型，`Result.timestamp` 仍是数字）：

```java
@Bean
public Jackson2ObjectMapperBuilderCustomizer longToString() {
    return builder -> builder.serializerByType(Long.class, ToStringSerializer.instance);
}
```

- **时间格式**：VO 字段上加 `@JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")`，`LocalDate` 默认就是 `yyyy-MM-dd`。
- **VO 不要直接返回实体**：`UserEntity` 有 `status`、`deleted`，即使密码有 `@JsonIgnore`，也不应该在接口里出现。
- **不需要改数据库**：现有 `user` 表字段够用。
- **Sa-Token 拦截器不用改**：`/users/**` 已被 `/**` 覆盖，必须登录。

### 5.3 文档与当前代码的差距（实现时对齐）

1. `GlobalExceptionHandler` 现在只处理 `NotLoginException` 和校验异常，`BusinessException` 会落到 500；
2. 登录失败还是 `Result.fail("用户名或密码错误")`，返回 `code=-1`、HTTP 200；
3. 注册并发冲突返回 `40900`，建议统一成 `10001`；
4. `RegisterVO.id` 目前是数字，改成字符串后才符合本文档。

---

## 6. 这一轮明确不做

- 修改资料 / 上传头像
- 修改密码
- 用户搜索、用户列表分页
- 关注 / 粉丝
- 观看历史
- 经验升级、等级计算
- 批量查询用户（评论/弹幕列表由各自模块联表解决）
