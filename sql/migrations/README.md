# 数据库迁移

`sql/*.sql` 是建库基线；本目录存放基线之后的增量迁移，按文件名版本顺序执行。

| 版本 | 内容 |
| --- | --- |
| `V001__watch_history.sql` | 新增 `watch_history` 表，用于观看进度上报、历史列表、删除/清空 |

已有开发库升级（在仓库根目录执行，执行一次即可，脚本可重复执行）：

```powershell
mysql -uroot -p -e "SOURCE sql/migrations/V001__watch_history.sql"
```

在 `cmd.exe` 中也可以使用输入重定向：`mysql -uroot -p < sql\migrations\V001__watch_history.sql`。Windows PowerShell 5.1 不支持 `<` 重定向，请使用上面的 `SOURCE` 写法。

全新环境先按顺序执行 `sql/user.sql`、`sql/video.sql`、`sql/interaction.sql`、`sql/danmaku.sql`、`sql/comment.sql`，再执行本目录的迁移脚本。迁移脚本目前不随应用自动执行，也没有引入 Flyway。
