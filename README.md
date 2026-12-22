# mimic-bilibili

一个仿哔哩哔哩的视频社区学习项目，采用 Spring Boot 后端 + Vue 3 前端。

主要用于个人练习，仅供学习交流。

## 功能

- **视频**：分区浏览、最新/热门、标题/简介搜索、视频详情与播放
- **用户**：注册、登录、退出、个人空间；Sa-Token 登录态使用 Redis 保存
- **创作**：视频投稿、编辑、逻辑删除，封面和视频通过后端上传至 OSS
- **互动**：点赞、投币、收藏/取消，我的收藏分页列表
- **观看历史**：播放页上报观看进度、历史记录分页、续播、删除单条和清空
- **评论与弹幕**：一级评论、两级回复、删除自己的评论；发送弹幕、按时间片拉取、删除自己的弹幕
- **页面**：首页、播放页、个人空间、我的收藏、观看历史、投稿页、登录页
- **部署**：Windows 启停脚本、Nginx 同源代理

## 技术栈

- **后端**：Java 17、Spring Boot 3、MyBatis-Plus、MySQL 8、Redis 6+、Sa-Token、Maven
- **前端**：Vue 3、TypeScript、Vite、Pinia、Vue Router、Element Plus、ArtPlayer
- **部署**：Nginx、Windows 脚本

## 目录结构

```text
bilibili-common/      通用返回体、异常、错误码
bilibili-framework/   Sa-Token、MyBatis-Plus、OSS 等基础配置
bilibili-business/    业务模块（user / video / interaction / danmaku / comment）
bilibili-web/         启动入口、配置文件和测试
bilibili-ui/          Vue 3 前端
sql/                  建表脚本与增量迁移
deploy/               Nginx 配置和 Windows 部署脚本
docs/                 功能规划等文档
```

## 快速开始

### 1. 准备环境

- JDK 17
- MySQL 8.0+
- Redis 6.0+（保存登录态，必须启动）
- Node.js 24 + pnpm 11（前端开发；已验证）
- 可选：Nginx（生产部署或 Windows 一键脚本）

### 2. 初始化数据库

在仓库根目录按顺序执行（`mysql` 需在 PATH 中）：

```powershell
mysql -uroot -p -e "SOURCE sql/user.sql"
mysql -uroot -p -e "SOURCE sql/video.sql"
mysql -uroot -p -e "SOURCE sql/interaction.sql"
mysql -uroot -p -e "SOURCE sql/danmaku.sql"
mysql -uroot -p -e "SOURCE sql/comment.sql"
mysql -uroot -p -e "SOURCE sql/migrations/V001__watch_history.sql"
```

前五个脚本是基础表结构；`V001__watch_history.sql` 是观看历史迁移脚本。迁移说明见 [sql/migrations/README.md](sql/migrations/README.md)。

### 3. 本地配置

本地开发配置位于 `bilibili-web/src/main/resources/application-dev.yaml`，该文件已被 `.gitignore` 忽略，不会提交到仓库。请按本机环境创建，至少配置：

- `spring.datasource.*`：MySQL 连接
- `spring.data.redis.*`：Redis 连接（登录态使用 DB 1）
- `mybatis-plus.mapper-locations: "classpath*:/mapper/**/*.xml"`
- `aliyun.oss.*`：阿里云 OSS（仅上传功能需要）

字段名可参考 [application-prod.yaml](bilibili-web/src/main/resources/application-prod.yaml)。生产环境配置通过环境变量注入，不含明文密钥。

### 4. 启动后端

```powershell
.\mvnw.cmd clean package
java -jar bilibili-web/target/bilibili-web-0.0.1-SNAPSHOT.jar
```

默认监听 `http://127.0.0.1:8080`。Linux/macOS 将 `.\mvnw.cmd` 换成 `./mvnw` 即可。启动前请确认 MySQL、Redis 已启动，且本地配置已完成。

### 5. 启动前端

```powershell
pnpm --dir bilibili-ui install
pnpm --dir bilibili-ui dev
```

打开 Vite 输出的地址（默认 `http://localhost:5173`）。开发环境下 `/api/` 会代理到 `http://127.0.0.1:8080`，详见 [bilibili-ui/README.md](bilibili-ui/README.md)。生产构建：

```powershell
pnpm --dir bilibili-ui build
```

### 6. Windows 一键脚本（可选）

仓库提供 `start.bat` / `stop.bat`，可启动后端、部署前端并启停 Nginx；使用前需要先启动 MySQL 和 Redis，并准备好本地配置和 Nginx。详见 [deploy/README.md](deploy/README.md)。

## 配置说明

- 登录态由 Sa-Token 保存到 Redis；Redis 未启动或连接失败时，登录和需要登录的接口不可用。重启后端不会丢失登录态。
- 本地开发配置和密码不要提交，`application-dev.yaml` 已被 `.gitignore` 忽略。
- 生产部署请参考 [application-prod.yaml](bilibili-web/src/main/resources/application-prod.yaml) 中的环境变量说明。
- 观看历史依赖 `V001__watch_history.sql`；升级已有数据库时需要先执行该迁移。

## 更多文档

- [前端说明与页面接口](bilibili-ui/README.md)
- [本地验证与 Nginx 部署](deploy/README.md)
- [数据库迁移](sql/migrations/README.md)
- [功能优先级与后续计划](docs/feature-priority.md)

## 说明

这是一个个人学习项目，界面和功能参考哔哩哔哩，仅用于学习与交流，非官方、非商用。视频、弹幕、评论等业务内容由使用者自行上传，项目不附带此类内容。
