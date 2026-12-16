#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
A股全景监测 · OTA 推送服务（aiohttp）
=====================================
在 server.py 的“拉取式检查”之上，增加真正的“服务端主动推送”能力：

    - GET  /manifest.json     版本清单（拉取兜底）
    - GET  /health            健康检查
    - GET  /apk/<file>        完整 APK 分发
    - GET  /www/<file>        热更新静态资源（兼容旧版）
    - WS   /ws                长连接：客户端连上后，服务端可在发布新版本时主动推送
    - POST /api/publish       发布接口：更新清单 + 向所有在线客户端广播升级通知
    - GET  /api/clients       查看当前在线连接数（运维）

“推送级实时”的根本限制：
    Android 第三方应用无法静默安装，最终安装仍需用户点击确认。
    本服务做到的是：发布即推送 -> App 立即收到 -> 自动下载校验 -> 弹安装确认。

启动：
    pip3 install aiohttp
    python3 push_server.py                 # 0.0.0.0:8899
    python3 push_server.py --port 9000

发布新版本（示例）：
    curl -X POST http://127.0.0.1:8899/api/publish \
      -H 'Content-Type: application/json' \
      -d '{"apkCode":5,"apkVersion":"3.2","apkUrl":"https://.../app.apk","apkMd5":"...","apkSize":20000000,"changelog":["修复..."]}'
"""
import argparse
import asyncio
import hashlib
import json
from datetime import datetime
from pathlib import Path

from aiohttp import web, WSMsgType

ROOT = Path(__file__).parent
MANIFEST = ROOT / "manifest.json"
clients: set = set()          # 在线 WebSocket 连接
_sequence = 0                 # 推送序号，便于客户端去重


def md5_of(path: Path) -> str:
    h = hashlib.md5()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(8192), b""):
            h.update(chunk)
    return h.hexdigest()


def read_manifest() -> dict:
    if not MANIFEST.exists():
        return {}
    try:
        return json.loads(MANIFEST.read_text(encoding="utf-8"))
    except Exception:
        return {}


def write_manifest(data: dict) -> None:
    MANIFEST.write_text(
        json.dumps(data, ensure_ascii=False, indent=2), encoding="utf-8"
    )


async def health(request):
    return web.json_response({
        "ok": True,
        "service": "aota-push-server",
        "clients": len(clients),
        "sequence": _sequence,
    })


async def manifest(request):
    return web.json_response(read_manifest())


async def api_clients(request):
    return web.json_response({"online": len(clients)})


async def ws_handler(request):
    """客户端长连接：注册 -> 保持心跳 -> 断开时清理。"""
    global _sequence
    ws = web.WebSocketResponse(heartbeat=25)
    await ws.prepare(request)
    clients.add(ws)
    # 连接建立后立即下发当前版本快照，客户端可据此判断是否需要升级
    mf = read_manifest()
    await ws.send_str(json.dumps({
        "type": "hello",
        "sequence": _sequence,
        "apkCode": mf.get("apkCode", 0),
        "apkVersion": mf.get("apkVersion", ""),
    }, ensure_ascii=False))
    try:
        async for msg in ws:
            if msg.type == WSMsgType.TEXT:
                # 允许客户端主动请求一次版本核对
                try:
                    payload = json.loads(msg.data)
                    if payload.get("action") == "ping":
                        await ws.send_str(json.dumps({"type": "pong", "sequence": _sequence}))
                except Exception:
                    pass
            elif msg.type in (WSMsgType.CLOSE, WSMsgType.CLOSED, WSMsgType.ERROR):
                break
    finally:
        clients.discard(ws)
    return ws


async def publish(request):
    """发布新版本：更新清单并广播给所有在线客户端。"""
    global _sequence
    try:
        body = await request.json()
    except Exception:
        return web.json_response({"error": "invalid json"}, status=400)

    mf = read_manifest()
    allowed = ["apkVersion", "apkCode", "apkUrl", "apkMd5", "apkSize",
               "minApkCode", "forceWeb", "changelog"]
    for key in allowed:
        if key in body:
            mf[key] = body[key]
    mf["publishedAt"] = datetime.now().strftime("%Y-%m-%d %H:%M:%S")
    write_manifest(mf)

    _sequence += 1
    message = json.dumps({
        "type": "update",
        "sequence": _sequence,
        "apkCode": mf.get("apkCode", 0),
        "apkVersion": mf.get("apkVersion", ""),
        "apkUrl": mf.get("apkUrl", ""),
        "apkMd5": mf.get("apkMd5", ""),
        "apkSize": mf.get("apkSize", 0),
        "changelog": mf.get("changelog", []),
    }, ensure_ascii=False)

    dead = []
    for ws in list(clients):
        try:
            await ws.send_str(message)
        except Exception:
            dead.append(ws)
    for ws in dead:
        clients.discard(ws)

    print(f"[PUSH] 广播升级 #{_sequence} -> {len(clients)} 个在线客户端, code={mf.get('apkCode')}")
    return web.json_response({
        "ok": True,
        "sequence": _sequence,
        "delivered": len(clients) - len(dead),
        "manifest": mf,
    })


async def static_file(request):
    """静态文件：apk/ 与 www/ 目录。"""
    rel = request.match_info.get("path", "")
    target = (ROOT / rel).resolve()
    if not str(target).startswith(str(ROOT.resolve())) or not target.is_file():
        raise web.HTTPNotFound()
    return web.FileResponse(target, headers={
        "Cache-Control": "no-cache",
        "Access-Control-Allow-Origin": "*",
    })


def cors_middleware():
    @web.middleware
    async def middleware(request, handler):
        resp = await handler(request)
        resp.headers.setdefault("Access-Control-Allow-Origin", "*")
        return resp
    return middleware


async def app_runner(host: str, port: int):
    app = web.Application(middlewares=[cors_middleware()])
    app.router.add_get("/health", health)
    app.router.add_get("/manifest.json", manifest)
    app.router.add_get("/api/clients", api_clients)
    app.router.add_post("/api/publish", publish)
    app.router.add_get("/ws", ws_handler)
    app.router.add_get("/{path:.*}", static_file)

    runner = web.AppRunner(app)
    await runner.setup()
    site = web.TCPSite(runner, host, port)
    await site.start()
    print("=" * 60)
    print(" A股全景监测 · OTA 推送服务 (aiohttp)")
    print(f" HTTP : http://{host}:{port}")
    print(f" WS   : ws://{host}:{port}/ws")
    print(f" 在线 : 当前 {len(clients)} 个客户端")
    mf = read_manifest()
    print(f" 清单 : apk={mf.get('apkVersion')} (code={mf.get('apkCode')})")
    print("=" * 60)
    await asyncio.Event().wait()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--host", default="0.0.0.0")
    ap.add_argument("--port", type=int, default=8899)
    args = ap.parse_args()
    asyncio.run(app_runner(args.host, args.port))


if __name__ == "__main__":
    main()
