# OTA 推送服务 · systemd 部署

让 `push_server.py` 常驻运行：开机自启、崩溃自动重启、日志进 journald。

## 一键安装

在有 systemd 的 Linux 服务器（Ubuntu/CentOS 等）上：

```bash
sudo bash deploy/install.sh          # 默认 8899 端口
sudo bash deploy/install.sh 9000     # 自定义端口
```

脚本会自动：建 `ota` 系统用户 → 部署代码到 `/opt/a-share-monitor` → 建 Python 虚拟环境并装依赖 → 设置权限 → 安装并启动服务。

## 常用运维命令

```bash
systemctl status ota-push              # 查看状态
journalctl -u ota-push -f              # 实时日志
sudo systemctl restart ota-push        # 重启
sudo systemctl stop ota-push           # 停止
curl http://127.0.0.1:8899/health      # 健康检查
curl http://127.0.0.1:8899/api/clients # 在线客户端数
```

## 发布新版本（触发推送）

```bash
cd /opt/a-share-monitor/ota-server
python3 /path/to/release.py --version 3.3 --changelog "新功能" --push-server http://127.0.0.1:8899
```

或手动：

```bash
curl -X POST http://127.0.0.1:8899/api/publish \
  -H 'Content-Type: application/json' \
  -d '{"apkCode":6,"apkVersion":"3.3","apkUrl":"<真实直链>","apkMd5":"...","apkSize":123,"changelog":["新功能"]}'
```

服务端会把更新**立即广播**给所有在线 App；离线的 App 在下次启动或 6 小时轮询时也会收到。

## 安全加固说明

`ota-push.service` 已启用 `ProtectSystem=strict`、`NoNewPrivileges`、`PrivateTmp` 等隔离；仅 `/opt/a-share-monitor/ota-server` 可写（publish 改清单需要）。服务以非登录的 `ota` 系统用户运行。

## 前置：公网域名 + HTTPS（强烈建议）

systemd 只负责"常驻"，公网访问建议再套 Nginx 反向代理 + Let's Encrypt HTTPS，让 App 用 `wss://` 长连接（更稳、不被运营商劫持）。Nginx 关键配置：

```nginx
server {
    listen 443 ssl;
    server_name ota.example.com;
    ssl_certificate     /etc/letsencrypt/live/ota.example.com/fullchain.pem;
    ssl_certificate_key /etc/letsencrypt/live/ota.example.com/privkey.pem;
    location / {
        proxy_pass http://127.0.0.1:8899;
        proxy_http_version 1.1;
        proxy_set_header Upgrade $http_upgrade;      # WebSocket 必需
        proxy_set_header Connection "upgrade";
        proxy_set_header Host $host;
        proxy_read_timeout 3600s;                    # 长连接保活
    }
}
```

配好后 App 系统中心服务器地址填 `https://ota.example.com`，会自动用 `wss://` 连接。
