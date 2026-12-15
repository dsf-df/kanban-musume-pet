# server

- `kanban_sync.py` + `kanban-sync.service`：云同步服务（Python 标准库，systemd，监听 127.0.0.1:8791，nginx 把 `/kanban/api/` 转给它）。只存加密数据，按 IP 限流，单个备份最多 1 MB。
- `site/`：放到网站 `/kanban/` 下的 `version.json`、内容库清单和台词（图片与 App 自带的 `assets/c/*.webp` 相同）。
