#!/usr/bin/env bash
# A股全景监测 · OTA 推送服务 systemd 一键安装 / 升级脚本
# 用法：sudo bash install.sh [端口]   默认 8899
set -euo pipefail

PORT="${1:-8899}"
APP_DIR="/opt/a-share-monitor"
SVC_USER="ota"
UNIT="/etc/systemd/system/ota-push.service"

echo "============================================"
echo " A股全景监测 · OTA 推送服务安装"
echo " 目录: $APP_DIR   端口: $PORT"
echo "============================================"

if [ "$(id -u)" -ne 0 ]; then
  echo "[ERR] 请用 sudo 以 root 运行"; exit 1
fi

REPO_DIR="$(cd "$(dirname "$0")/.." && pwd)"

# 1) 专用运行用户（无登录 shell）
if ! id -u "$SVC_USER" >/dev/null 2>&1; then
  useradd --system --no-create-home --shell /usr/sbin/nologin "$SVC_USER"
  echo "[OK] 创建系统用户 $SVC_USER"
else
  echo "[OK] 用户 $SVC_USER 已存在"
fi

# 2) 部署代码
mkdir -p "$APP_DIR"
cp -r "$REPO_DIR/ota-server" "$APP_DIR/ota-server"
echo "[OK] 代码已复制到 $APP_DIR/ota-server"

# 3) 虚拟环境 + 依赖
if [ ! -x "$APP_DIR/venv/bin/python3" ]; then
  python3 -m venv "$APP_DIR/venv"
fi
"$APP_DIR/venv/bin/pip" install --upgrade pip >/dev/null
"$APP_DIR/venv/bin/pip" install aiohttp requests
echo "[OK] Python 虚拟环境与依赖就绪"

# 4) 修正 unit 中的端口（若非默认）
if [ "$PORT" != "8899" ]; then
  sed -i "s/--port 8899/--port $PORT/" "$REPO_DIR/deploy/ota-push.service"
fi

# 5) 权限：代码只读给 ota，但 manifest 需可写
chown -R "$SVC_USER:$SVC_USER" "$APP_DIR"
chmod -R u+rwX,go-rwx "$APP_DIR"
echo "[OK] 目录权限已设置"

# 6) 安装 systemd unit
cp "$REPO_DIR/deploy/ota-push.service" "$UNIT"
systemctl daemon-reload
systemctl enable ota-push
systemctl restart ota-push
echo "[OK] systemd 服务已启用并启动"

# 7) 状态检查
sleep 2
echo "============================================"
if systemctl is-active --quiet ota-push; then
  echo "[PASS] 服务运行中"
else
  echo "[WARN] 服务未运行，查看日志：journalctl -u ota-push -n 50"
fi
systemctl --no-pager status ota-push | head -20 || true
echo ""
echo "常用命令："
echo "  查看日志   journalctl -u ota-push -f"
echo "  重启       sudo systemctl restart ota-push"
echo "  停止       sudo systemctl stop ota-push"
echo "  健康检查   curl http://127.0.0.1:$PORT/health"
echo "============================================"
