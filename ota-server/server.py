#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
A股全景监测 · 本地 OTA 升级服务器
==================================
用途：为本 APK 提供真实的「检查更新 → 下载 → 安装」链路演示。

启动：
    python3 server.py            # 默认 0.0.0.0:8899
    python3 server.py --port 9000

Android 模拟器访问宿主机用 10.0.2.2；真机用电脑局域网 IP（如 192.168.1.10）。
APK 内「系统中心 → OTA 服务器地址」改成 http://<地址>:8899 即可。

端点：
    GET /manifest.json      版本清单
    GET /www/<file>         热更新静态资源（含 index.html）
    GET /apk/<file>         完整 APK 包
    GET /health             健康检查
"""
import argparse
import hashlib
import json
import os
from http.server import ThreadingHTTPServer, SimpleHTTPRequestHandler
from pathlib import Path

ROOT = Path(__file__).parent


def md5_of(path: Path) -> str:
    h = hashlib.md5()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(8192), b""):
            h.update(chunk)
    return h.hexdigest()


class Handler(SimpleHTTPRequestHandler):
    def __init__(self, *a, **kw):
        super().__init__(*a, directory=str(ROOT), **kw)

    def _json(self, obj, code=200):
        body = json.dumps(obj, ensure_ascii=False, indent=2).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        # 允许跨源，便于调试；生产环境应收紧
        self.send_header("Access-Control-Allow-Origin", "*")
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        if self.path.startswith("/manifest.json"):
            mf = ROOT / "manifest.json"
            if not mf.exists():
                return self._json({"error": "no manifest"}, 404)
            return self._json(json.loads(mf.read_text(encoding="utf-8")))
        if self.path.startswith("/health"):
            return self._json({"ok": True, "service": "aota-ota-server"})
        return super().do_GET()

    def log_message(self, fmt, *args):
        # 精简日志
        print("[OTA] %s - %s" % (self.address_string(), fmt % args))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--host", default="0.0.0.0")
    ap.add_argument("--port", type=int, default=8899)
    args = ap.parse_args()

    print("=" * 56)
    print(" A股全景监测 · OTA 升级服务器")
    print(" 监听: http://%s:%d" % ("0.0.0.0" if args.host == "0.0.0.0" else args.host, args.port))
    print(" 模拟器填: http://10.0.2.2:%d" % args.port)
    print(" 真机填  : http://<电脑局域网IP>:%d" % args.port)
    print("=" * 56)

    # 启动时打印当前版本与校验值，便于核对
    mf = ROOT / "manifest.json"
    if mf.exists():
        data = json.loads(mf.read_text(encoding="utf-8"))
        print(" 当前清单: apk=%s(w%s) web=%s" % (
            data.get("apkVersion"), data.get("apkCode"), data.get("webVersion")))
        idx = ROOT / "www" / "index.html"
        if idx.exists():
            print(" www/index.html MD5 = %s" % md5_of(idx))

    srv = ThreadingHTTPServer((args.host, args.port), Handler)
    try:
        srv.serve_forever()
    except KeyboardInterrupt:
        print("\n[OTA] 服务已停止")
        srv.shutdown()


if __name__ == "__main__":
    main()
