#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
发布新版本：读取本地 APK -> 计算 MD5/大小 -> 更新 manifest -> 向在线 App 广播。

用法：
    python3 publish.py                          # 自动找 ../A股全景监测_原生版.apk
    python3 publish.py --apk /path/to/app.apk --url <下载URL> --version 3.2 --code 5 \
        --server http://127.0.0.1:8899 --changelog "新增功能A" --changelog "修复B"

说明：
    - apkUrl 建议指向 GitHub Releases 的直链，或自建静态服务器。
    - 只有 push_server.py 在运行时，广播才会送达在线客户端；
      否则 manifest 仍会更新，客户端下次连接/轮询时也能取到。
"""
import argparse
import hashlib
import json
import sys
from datetime import datetime
from pathlib import Path

import urllib.request

ROOT = Path(__file__).parent
MANIFEST = ROOT / "manifest.json"


def md5_of(path: Path) -> str:
    h = hashlib.md5()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(8192), b""):
            h.update(chunk)
    return h.hexdigest()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--apk", default=str(ROOT.parent / "A股全景监测_原生版.apk"))
    ap.add_argument("--url", default="", help="APK 下载直链（GitHub Releases 等）")
    ap.add_argument("--version", default="")
    ap.add_argument("--code", type=int, default=0)
    ap.add_argument("--server", default="http://127.0.0.1:8899")
    ap.add_argument("--changelog", action="append", default=[])
    args = ap.parse_args()

    apk = Path(args.apk)
    if not apk.is_file():
        print(f"[ERR] APK 不存在: {apk}")
        sys.exit(1)

    mf = json.loads(MANIFEST.read_text(encoding="utf-8"))
    version = args.version or mf.get("apkVersion", "")
    code = args.code or int(mf.get("apkCode", 0)) + 1
    url = args.url or mf.get("apkUrl", "")

    if not url or "OWNER/REPO" in url or "example.invalid" in url:
        print("[WARN] apkUrl 仍是占位地址，请通过 --url 指定真实下载直链，否则客户端无法下载。")

    payload = {
        "apkVersion": version,
        "apkCode": code,
        "apkUrl": url,
        "apkMd5": md5_of(apk),
        "apkSize": apk.stat().st_size,
        "changelog": args.changelog or mf.get("changelog", []),
        "publishedAt": datetime.now().strftime("%Y-%m-%d %H:%M:%S"),
    }
    print("[INFO] 发布内容:")
    print(json.dumps(payload, ensure_ascii=False, indent=2))

    req = urllib.request.Request(
        args.server.rstrip("/") + "/api/publish",
        data=json.dumps(payload).encode("utf-8"),
        headers={"Content-Type": "application/json"},
        method="POST",
    )
    try:
        with urllib.request.urlopen(req, timeout=15) as resp:
            result = json.loads(resp.read().decode("utf-8"))
            print(f"[OK] 已发布，广播送达 {result.get('delivered', 0)} 个在线客户端，seq={result.get('sequence')}")
    except Exception as e:
        print(f"[WARN] 推送服务不可达（{e}），manifest 未更新。请先启动 push_server.py 或手动更新 manifest.json。")
        sys.exit(2)


if __name__ == "__main__":
    main()
