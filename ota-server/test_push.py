#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""端到端验证 WebSocket 推送链路：连接 -> hello -> 发布 -> 收到 update。

测试会临时改写 manifest，结束时自动恢复，不污染真实清单。
"""
import asyncio
import json
import sys
from pathlib import Path

import aiohttp

WS = "http://127.0.0.1:8899/ws"
PUB = "http://127.0.0.1:8899/api/publish"
MANIFEST = Path(__file__).parent / "manifest.json"


async def main():
    backup = MANIFEST.read_text(encoding="utf-8")
    try:
        async with aiohttp.ClientSession() as session:
            async with session.ws_connect(WS) as ws:
                hello = json.loads((await ws.receive()).data)
                assert hello.get("type") == "hello", hello
                print("[OK] 连接建立，收到 hello:", hello.get("type"), "code=", hello.get("apkCode"))

                payload = {
                    "apkVersion": "3.2-native-push", "apkCode": 5,
                    "apkUrl": "https://example.invalid/app.apk",
                    "apkMd5": "bf04cb5754f1ab7c2824a3522fcf5312",
                    "apkSize": 13290633,
                    "changelog": ["推送级实时 OTA"],
                }
                async with session.post(PUB, json=payload) as resp:
                    result = await resp.json()
                    assert result.get("ok"), result
                    print("[OK] publish 成功, delivered=", result.get("delivered"), "seq=", result.get("sequence"))

                msg = json.loads((await ws.receive()).data)
                assert msg.get("type") == "update", msg
                assert msg.get("apkCode") == 5, msg
                print("[OK] 客户端收到 update 推送: code=", msg.get("apkCode"), "seq=", msg.get("sequence"))
        print("[PASS] WebSocket 推送链路端到端验证通过")
        return 0
    finally:
        MANIFEST.write_text(backup, encoding="utf-8")
        print("[INFO] manifest 已恢复原状")


if __name__ == "__main__":
    sys.exit(asyncio.run(main()))
