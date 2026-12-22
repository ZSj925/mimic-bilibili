# Windows 本地验证与 Linux 部署

以下命令从仓库根目录执行。前端通过同源 `/api/` 调用 Spring Boot。开发时由 Vite 代理，上线后由 Nginx 去掉前缀并转发给 `127.0.0.1:8080`。例如 `/api/videos` 对应后端 `/videos`。

## 构建前端

```powershell
pnpm --dir bilibili-ui install --frozen-lockfile
pnpm --dir bilibili-ui build
```

构建产物位于 `bilibili-ui/dist/`。服务器只需提供该目录内的静态文件，无需安装 Node.js。

## Windows 本地（可选）

Windows 启停脚本需要一个独立的 [Nginx Windows 发行包](https://nginx.org/en/download.html)。请自行下载官方 ZIP，解压到 `deploy/.local/nginx-<版本>/`（该目录已被 Git 忽略），或设置环境变量 `BILIBILI_NGINX_HOME` 指向 Nginx 目录。请使用独立实例，避免与已有站点争用端口、站点文件或配置。下文命令以 `deploy/.local/nginx-1.30.9` 为例，按实际解压目录调整即可。

### 启动后端

已有 IDE 后端监听 8080 时可以跳过。使用 JDK 17，准备好开发数据库和本地 `application-dev.yaml`，并确保 MySQL 和 Redis 6.0+ 可用（本地 Redis 连接配置在 `application-dev.yaml`，保存在 DB `1`；生产环境需在部署配置中另行提供 Redis 连接和密码）。视频投稿还需配置 OSS。后端独立运行，Windows 本地可以在另一个 PowerShell 终端执行以下命令。

```powershell
.\mvnw.cmd package
$jar = (Get-ChildItem .\bilibili-web\target\bilibili-web-*.jar | Select-Object -First 1).FullName
java -jar $jar --server.address=127.0.0.1 --server.port=8080
```

部分 Windows JDK 17 在默认临时目录启动 Tomcat 时可能出现 `Unable to establish loopback connection`。若复现此错误，可为该进程指定一个已存在的短临时路径。已验证的命令如下。

```powershell
java "-Djdk.net.unixdomain.tmpdir=D:/tmp" -jar $jar --server.address=127.0.0.1 --server.port=8080
```

### 发布并验证

```powershell
$nginxHome = (Resolve-Path .\deploy\.local\nginx-1.30.9).Path
.\deploy\windows.ps1 -NginxHome $nginxHome -Action Deploy
.\deploy\smoke.ps1
```

浏览器打开 [本地首页](http://127.0.0.1:8180/)。Deploy 将 `dist` 内容复制到 `html/bilibili/`，将 [Windows 主配置](nginx/windows.conf) 复制到 `conf/windows.conf`，通过语法检查后启动或重载。更新前端时重新构建并再次 Deploy。

`smoke.ps1` 验证首页、深链接刷新、脚本资源、缺失资源 404、会话查询、分区、热门列表和游客权限。它不请求视频详情 API，避免播放量增加。脚本默认请求本机，部署到服务器后也可在本机用 `-BaseUrl https://实际域名` 检查同一组接口。

单独校验已部署的配置或停止本项目的 Nginx 时，分别使用以下命令。

```powershell
.\deploy\windows.ps1 -NginxHome $nginxHome -Action Validate
.\deploy\windows.ps1 -NginxHome $nginxHome -Action Stop
```

脚本通过 `logs/bilibili.pid` 定位实例。停止 Nginx 不会终止 Java 进程。独立终端运行的 Java 可用 Ctrl+C 停止。

## Linux 服务器

将前端构建产物和 [Linux 站点配置](nginx/bilibili.conf) 复制到服务器。下例假设此时的工作目录包含 `bilibili-ui/dist` 和 `deploy/nginx`。将配置中的 `server_name _` 替换为实际域名，并确认主配置的 http 块包含 `/etc/nginx/conf.d/*.conf`。

```bash
sudo mkdir -p /opt/bilibili/frontend
sudo cp -r bilibili-ui/dist/. /opt/bilibili/frontend/
sudo cp deploy/nginx/bilibili.conf /etc/nginx/conf.d/bilibili.conf
sudo nginx -t && sudo systemctl reload nginx
```

后端使用独立生产配置和 `--spring.profiles.active=prod` 启动，并按 [application-prod.yaml](../bilibili-web/src/main/resources/application-prod.yaml) 的注释提供环境变量。以上示例假设后端与 Nginx 同机。服务分机时需同时修改两个 proxy_pass 地址。

请在**干净检出**（不含本地 `application-dev.yaml`）中构建发布包。若在已配置本地开发环境的目录中构建，Maven 会把被忽略的 `application-dev.yaml` 一并打进 JAR，分发前必须确认包内没有该文件：

```powershell
# PowerShell 示例：输出应只有 application.yaml / application-prod.yaml / application-dev.example.yaml
Add-Type -AssemblyName System.IO.Compression.FileSystem
$jar = (Get-ChildItem .\bilibili-web\target\bilibili-web-*.jar | Select-Object -First 1).FullName
$zip = [System.IO.Compression.ZipFile]::OpenRead($jar)
try { $zip.Entries | Where-Object FullName -like 'BOOT-INF/classes/application*' | Select-Object -ExpandProperty FullName } finally { $zip.Dispose() }
```

仓库只包含源码与配置模板，**不要上传本机构建出的 JAR**（`target/` 已忽略）。还需要为生产环境配置 HTTPS、强密码和实际的 OSS 访问策略。

## 验收要点

- 只有 `/api/upload` 使用 510 MB 请求体上限、600 秒读写超时并关闭请求缓冲。后端单个视频限制 500 MB，封面限制 5 MB。
- 首页刷新时重新验证 index.html。带哈希的静态资源缓存一年，缺失时返回 404。其他前端路径交给 Vue Router 处理。
- 生产环境应为实际域名配置 HTTPS 证书或使用前置 TLS 终止。当前站点片段只提供 HTTP 入口；前端通过 `satoken` 请求头携带会话凭证（已禁用 Cookie 写入），正式上线前必须补上 HTTPS，避免凭证以明文经过网络。
- 视频和封面直接来自 OSS。HTTPS 站点应返回 HTTPS 媒体地址，检查防盗链、浏览器所需的跨域策略和 Range 支持。以下命令只请求开头 1024 字节，预期得到 206 和正确的 Content-Range。

```bash
curl -sS -D - -o /dev/null -H "Range: bytes=0-1023" "https://<bucket>.<endpoint>/<object>"
```
