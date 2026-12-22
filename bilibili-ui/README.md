# 哔哩哔哩视频社区

前端使用 Vue 3、TypeScript、Vite、Pinia 和 Vue Router。播放器使用 ArtPlayer 和弹幕插件。运行环境已用 Node.js 24 和 pnpm 11 验证。

在本目录运行 `pnpm install --frozen-lockfile`，再运行 `pnpm dev`。开发时 Vite 将 /api/ 代理到本机 8080。可在 .env.development.local 设置 BACKEND_URL。生产构建只使用同源 /api/，由 [Nginx 转发](../deploy/README.md)。

- `pnpm check` 检查 Vue 与 TypeScript 类型。
- `pnpm build` 先检查类型，再生成 dist。
- `pnpm preview` 在本机预览最近的构建。

## 接口与页面

接口集中在 [api.ts](src/api.ts)，返回模型见 [types.ts](src/types.ts)。用户、视频、评论和弹幕的长 ID 均按字符串传递。只有业务码 40100 会触发登录失效处理。

| 地址 | 行为 |
| --- | --- |
| / | 搜索视频，按末级分区、最新或热门筛选。未筛选的最新列表展示热门轮播 |
| /video/:id | 按 120 秒时间片加载弹幕，支持点赞、收藏、投币和评论。作者可编辑视频，删除视频后返回个人空间 |
| /space/:id | 公开资料和投稿列表，支持在当前空间搜索。本人可查看硬币余额、编辑或删除自己的投稿 |
| /favorites | 登录后按收藏时间倒序查看我的收藏，支持分页、播放和取消收藏 |
| /history | 登录后按观看时间倒序查看历史，支持分页、续播、删除单条记录和确认清空 |
| /creator/upload | 登录后上传视频、截帧或选择封面、选择分区并发布 |
| /login | 登录或注册，成功后返回之前请求的投稿、收藏或历史页 |

登录后点击顶部头像可以打开“我的收藏”和“观看历史”。收藏列表调用 `GET /users/me/favorites`，沿用播放页的取消收藏接口。历史列表调用 `GET /users/me/history`。点击未看完的视频会从记录的秒数继续播放，看完的视频从头开始。

**观看历史依赖数据库迁移** [V001__watch_history.sql](../sql/migrations/V001__watch_history.sql)，部署说明见[迁移文档](../sql/migrations/README.md)。登录用户开始播放后，前端约每 15 秒通过 `PUT /videos/{id}/progress` 上报一次进度，暂停、播完、切到后台和离开页面时补报变化的进度。同步失败不影响播放。单条删除和清空分别调用 `DELETE /users/me/history/{videoId}` 和 `DELETE /users/me/history`，不删除视频。

顶部搜索框按回车或点击放大镜提交。首页和个人空间通过 `GET /videos` 的 `keyword` 参数搜索标题或简介，最多 50 个字符。个人空间同时传入 `userId`，其他页面提交搜索会跳转到首页。关键词保存在地址栏，清空后恢复当前筛选下的列表。

编辑视频时，前端通过 `GET /videos/{id}/edit` 回填信息，不增加播放量。保存时用 `PUT /videos/{id}` 更新标题、分区、简介和封面地址。只有更换封面时才上传图片，视频文件和时长保持不变。

删除视频时，确认标题后才会调用 `DELETE /videos/{id}`。后端执行逻辑删除，保留 OSS 文件。返回首页时刷新列表和轮播。

弹幕列表没有作者字段，前端仅对本次打开页面后本人新发的弹幕显示删除按钮。评论回复每层最多从服务端取 10 条。首页和同分区热门使用真实视频列表，不附带演示投稿。浏览器播放能力还取决于上传文件的实际编码。

## 插画

[海边列车横幅](src/assets/coast.webp) 由内置 imagegen 生成，转换成 WebP 后供首页、个人空间和登录页使用。生成提示词如下。

> A very wide panorama, ratio 3:1 or wider, exquisite full-bleed banner illustration for a Chinese anime video website. A radiant summery seaside train town with a winding railway, teal ocean sparkling under a vivid cyan blue sky and towering fluffy white cumulus, little seagulls, green headlands and sunlit rooftops. On the right at 72% width a charming cheerful adult anime girl with flowing dark navy hair, pink hair clips, large white headphones with pink accents, airy white shirt and blue scarf turning to look towards us, breeze, cute original small white cat companion. Mint commuter train crosses the midground on left. Beautiful hand painted Japanese animated film background art, richly detailed atmospheric perspective, clean cel lines, strong turquoise blue and white with small pink accents. Crucial: this gets cropped to a very thin strip of the MIDDLE 35% of the image height so center her eyes exactly halfway down, place the train at same height and keep all important elements on that horizontal line. No words or lettering, no logo, no graphics, no panels, no border.
