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
| / | 查看热门轮播、最新或热门列表，按末级分区筛选 |
| /video/:id | 加载一次详情并计入播放量。按 120 秒时间片加载弹幕，同步点赞、收藏、投币和评论 |
| /space/:id | 公开资料、投稿列表，本人额外可见硬币余额 |
| /creator/upload | 登录后上传视频、截帧或选择封面、选择分区并发布 |
| /login | 登录或注册，来自投稿页的用户成功后自动回到投稿页 |

弹幕列表没有作者字段，前端仅对本次打开页面后本人新发的弹幕显示删除按钮。评论回复每层最多从服务端取 10 条。首页和同分区热门使用真实视频列表，不附带演示投稿。浏览器播放能力还取决于上传文件的实际编码。

## 插画

[海边列车横幅](src/assets/coast.webp) 由内置 imagegen 生成，转换成 WebP 后供首页、个人空间和登录页使用。生成提示词如下。

> A very wide panorama, ratio 3:1 or wider, exquisite full-bleed banner illustration for a Chinese anime video website. A radiant summery seaside train town with a winding railway, teal ocean sparkling under a vivid cyan blue sky and towering fluffy white cumulus, little seagulls, green headlands and sunlit rooftops. On the right at 72% width a charming cheerful adult anime girl with flowing dark navy hair, pink hair clips, large white headphones with pink accents, airy white shirt and blue scarf turning to look towards us, breeze, cute original small white cat companion. Mint commuter train crosses the midground on left. Beautiful hand painted Japanese animated film background art, richly detailed atmospheric perspective, clean cel lines, strong turquoise blue and white with small pink accents. Crucial: this gets cropped to a very thin strip of the MIDDLE 35% of the image height so center her eyes exactly halfway down, place the train at same height and keep all important elements on that horizontal line. No words or lettering, no logo, no graphics, no panels, no border.
