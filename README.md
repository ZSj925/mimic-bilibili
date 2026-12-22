# 黄瓜小站 · 视频社区（mimic-bilibili）

黄瓜小站是一个面向学习与技术实践的全栈视频社区项目，后端使用 Spring Boot 3，前端使用 Vue 3。仓库名沿用 `mimic-bilibili`；界面和交互参考哔哩哔哩，使用自有的「黄瓜小站」品牌与青瓜绿配色，非官方项目，仅供学习交流。

## 功能

- **视频浏览**：分区筛选、最新/热门排序、标题/简介关键词搜索、热门轮播、视频详情与播放
- **账号**：注册、登录、退出、游客可读；Sa-Token 登录态保存到 Redis，服务重启后仍然有效
- **创作**：视频投稿、编辑、逻辑删除；封面和视频上传到阿里云 OSS，可在个人空间管理自己的投稿
- **互动**：点赞、投币、收藏/取消收藏、我的收藏分页
- **观看历史**：播放页上报进度、历史分页、续播、删除单条和清空记录
- **评论与弹幕**：一级评论、两级回复、删除自己的评论；发送弹幕、按时间片加载、删除自己的弹幕
- **页面**：首页、播放页、个人空间、我的收藏、观看历史、投稿/编辑页、登录页、404
- **部署**：Nginx 同源 `/api` 代理、Windows 启停脚本与 Linux 站点配置、部署后冒烟脚本

## 技术栈

| 层 | 技术 |
| --- | --- |
| 后端 | Java 17、Spring Boot 3.5、MyBatis-Plus、Sa-Token、Maven |
| 数据 | MySQL 8、Redis 6+（登录态使用 DB 1） |
| 前端 | Vue 3、TypeScript、Vite、Pinia、Vue Router、Element Plus、ArtPlayer |
| 文件存储 | 阿里云 OSS（仅投稿上传需要） |
| 部署 | Nginx、Windows PowerShell 脚本 |

## 目录结构

```text
bilibili-common/      通用返回体、异常、错误码
bilibili-framework/   Sa-Token、MyBatis-Plus、OSS 等基础配置
bilibili-business/    业务模块（user / video / interaction / danmaku / comment）
bilibili-web/         启动入口、配置文件和后端测试
bilibili-ui/          Vue 3 前端
sql/                  建表脚本与增量迁移
deploy/               Nginx 配置、Windows 脚本和部署说明
docs/                 功能现状、路线与本地配置示例
```

## 快速开始

### 1. 准备环境

- JDK 17（Lombok 需要 JDK 17；已验证 17.0.12）
- MySQL 8.0+
- Redis 6.0+（必须启动，登录和需要登录的接口依赖它）
- Node.js 24 + pnpm 11（前端开发；已验证）
- 可选：Nginx（仅 Windows 一键脚本或生产部署需要）

### 2. 初始化数据库

在仓库根目录按顺序执行（`mysql` 需在 PATH 中；脚本会创建并使用 `bilibili` 库）：

```powershell
mysql -uroot -p -e "SOURCE sql/user.sql"
mysql -uroot -p -e "SOURCE sql/video.sql"
mysql -uroot -p -e "SOURCE sql/interaction.sql"
mysql -uroot -p -e "SOURCE sql/danmaku.sql"
mysql -uroot -p -e "SOURCE sql/comment.sql"
mysql -uroot -p -e "SOURCE sql/migrations/V001__watch_history.sql"
```

前五个脚本是基础表结构；`V001__watch_history.sql` 是观看历史迁移脚本，可重复执行。已有旧库升级时只需执行迁移脚本，说明见 [数据库迁移](sql/migrations/README.md)。

### 3. 本地配置

`application-dev.yaml` 已被 `.gitignore` 忽略，不会提交到仓库。复制示例文件后按本机环境填写：

```powershell
Copy-Item bilibili-web/src/main/resources/application-dev.example.yaml bilibili-web/src/main/resources/application-dev.yaml
```

需要配置的内容：

- `spring.datasource.*`：MySQL 地址、用户名和密码
- `spring.data.redis.*`：Redis 连接（登录态使用 DB 1；本地 Redis 无密码时留空）
- `aliyun.oss.*`：阿里云 OSS（不配置时应用仍可启动，浏览、登录和互动可用，但投稿上传不可用）

示例见 [application-dev.example.yaml](bilibili-web/src/main/resources/application-dev.example.yaml)，生产环境变量见 [application-prod.yaml](bilibili-web/src/main/resources/application-prod.yaml)。

> 本机工作区里的 `application-dev.yaml` 会被 Maven 一起打包进 JAR，请勿分发本机构建产物。对外发布前请在干净检出中重新构建，并确认包内没有 `BOOT-INF/classes/application-dev.yaml`。

### 4. 启动后端

确保 MySQL、Redis 已启动，且第 3 步的本地配置已完成：

```powershell
.\mvnw.cmd clean package
java -jar bilibili-web/target/bilibili-web-0.0.1-SNAPSHOT.jar
```

默认访问 `http://127.0.0.1:8080`。Linux/macOS 将 `.\mvnw.cmd` 换成 `./mvnw` 即可。`clean package` 会运行后端测试；只想打包可加 `-DskipTests`。生产环境请使用 `--spring.profiles.active=prod` 并通过环境变量注入凭据，详见 [部署说明](deploy/README.md)。

### 5. 启动前端

```powershell
pnpm --dir bilibili-ui install --frozen-lockfile
pnpm --dir bilibili-ui dev
```

打开 Vite 输出的地址（默认 `http://localhost:5173`）。开发环境下 `/api/` 会代理到 `http://127.0.0.1:8080`，可在 `bilibili-ui/.env.development.local` 中设置 `BACKEND_URL` 覆盖。生产构建：

```powershell
pnpm --dir bilibili-ui build
```

产物位于 `bilibili-ui/dist/`，前端接口、页面行为和开发细节见 [bilibili-ui/README.md](bilibili-ui/README.md)。

### 6. Windows 一键脚本（可选）

仓库提供 `start.bat` / `stop.bat`，会部署前端到 Nginx 并启停后端。使用前需要先启动 MySQL、Redis，准备好本地配置和 Nginx：将官方 Nginx Windows 包解压到 `deploy/.local/`，或设置环境变量 `BILIBILI_NGINX_HOME` 指向 Nginx 目录。脚本默认复用已运行的后端（例如 IDE 启动的 8080），不会主动停止外部后端。详见 [deploy/README.md](deploy/README.md)。

## 测试与检查

在已完成本地配置、MySQL 与 Redis 可用的前提下：

```powershell
# 后端：7 个测试类、59 个用例
.\mvnw.cmd test

# 前端：Vue/TypeScript 类型检查与生产构建
pnpm --dir bilibili-ui check
pnpm --dir bilibili-ui build
```

后端测试包含业务 Service 的 Mockito 单元测试、观看历史 Controller 的 MockMvc 测试，以及游客权限和 Spring 上下文测试；Spring 相关测试会读取本地配置并连接 MySQL/Redis。部署后可在仓库根目录执行 `.\deploy\smoke.ps1` 做只读冒烟检查。

## 配置与部署说明

- 登录态由 Sa-Token 保存到 Redis；前端通过 `satoken` 请求头携带凭证，应用不写入浏览器 Cookie，且不输出含 token 的 Sa-Token 操作日志。Redis 未启动或连接失败时，登录和需要登录的接口不可用；重启后端不会丢失登录态。
- 开发凭据只放在被忽略的 `application-dev.yaml`；生产配置通过环境变量注入，必填变量、Redis、OSS 和 Nginx 配置见 [application-prod.yaml](bilibili-web/src/main/resources/application-prod.yaml) 与 [部署说明](deploy/README.md)。
- 观看历史依赖 `V001__watch_history.sql`；已有数据库升级前需要先执行迁移。
- 本仓库没有提交 `.idea/`、`.dsh/`、`logs/`、`target/`、`dist/`、`node_modules/`、`deploy/.local/` 等本机生成内容，克隆后按上述步骤初始化即可。

## 已知限制

- 没有管理员、角色、内容审核或举报功能；评论和弹幕发送后直接展示，公开部署 UGC 前需要补齐治理能力。
- 没有标签/话题、收藏夹分组、关注/粉丝、站内通知和资料编辑；搜索只匹配标题和简介。
- 没有接口限流、评论/弹幕频率限制和敏感词过滤；没有 CI 和浏览器端自动化测试。
- 视频直接播放 OSS 原文件，没有转码、多清晰度、CDN 或私有读 URL；删除视频只做逻辑删除，不清理 OSS 文件。
- 投币上限（每人每视频最多 2 币）的校验仍是“先查后写”，极端并发下可能超出上限；公开部署前应改为带条件的原子更新。
- OSS 地址校验目前只匹配公共域名前缀，上传只校验扩展名和声明的 Content-Type；公开部署前建议改为 URI 精确校验并增加内容嗅探。
- 删除一级评论只逻辑删除评论本身，回复会随之不可见，但 `comment_count` 只减 1；需要明确级联或保留策略并校正计数。
- 已知问题的修复优先级见 [功能现状与后续路线](docs/feature-priority.md)。

## 更多文档

- [前端说明与页面接口](bilibili-ui/README.md)
- [本地验证、Windows 脚本与 Linux 部署](deploy/README.md)
- [数据库迁移](sql/migrations/README.md)
- [功能现状与后续路线](docs/feature-priority.md)

## 说明

这是一个个人学习项目，界面和功能参考哔哩哔哩，使用「黄瓜小站」作为演示品牌，非官方、非商用。视频、弹幕、评论等内容由使用者自行上传，项目不附带此类内容。
