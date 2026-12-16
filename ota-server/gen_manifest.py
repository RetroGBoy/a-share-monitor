#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
生成 OTA manifest.json（自动计算文件 MD5，避免手写校验值出错）。

用法：
    python3 gen_manifest.py \
        --apk-version 1.1.0 --apk-code 2 \
        --web-version 1.1.0 \
        --changelog "新增OTA在线升级" "新增设备识别与网络状态" \
        --apk ../A股全景监测.apk

不传 --apk 时，manifest 中 apkUrl/apkMd5 留空（仅演示 Web 热更新）。
"""
import argparse
import hashlib
import json
from pathlib import Path

ROOT = Path(__file__).parent


def md5_of(path: Path) -> str:
    h = hashlib.md5()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(8192), b""):
            h.update(chunk)
    return h.hexdigest()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--apk-version", default="1.1.0")
    ap.add_argument("--apk-code", type=int, default=2)
    ap.add_argument("--web-version", default="1.1.0")
    ap.add_argument("--changelog", nargs="*", default=[])
    ap.add_argument("--apk", default="")
    ap.add_argument("--min-apk-code", type=int, default=1)
    args = ap.parse_args()

    # Web 热更新包
    web_file = ROOT / "www" / "index.html"
    web_md5 = md5_of(web_file) if web_file.exists() else ""
    web_size = web_file.stat().st_size if web_file.exists() else 0

    # 完整包（可选）
    apk_md5, apk_size, apk_url = "", 0, ""
    if args.apk:
        apk_path = Path(args.apk)
        if apk_path.exists():
            apk_md5 = md5_of(apk_path)
            apk_size = apk_path.stat().st_size
            apk_url = "apk/" + apk_path.name
            # 复制 APK 到服务器目录
            import shutil
            dst = ROOT / "apk"
            dst.mkdir(exist_ok=True)
            shutil.copy2(apk_path, dst / apk_path.name)
            print("已复制 APK ->", dst / apk_path.name)

    manifest = {
        "apkVersion": args.apk_version,
        "apkCode": args.apk_code,
        "apkUrl": apk_url,
        "apkMd5": apk_md5,
        "apkSize": apk_size,
        "webVersion": args.web_version,
        "webUrl": "www/index.html",
        "webMd5": web_md5,
        "webSize": web_size,
        "minApkCode": args.min_apk_code,
        "forceWeb": False,
        "publishedAt": __import__("datetime").datetime.now().strftime("%Y-%m-%d %H:%M:%S"),
        "changelog": args.changelog or [
            "新增 OTA 在线升级（热更新 + 完整包）",
            "新增终端设备识别",
            "新增实时网络状态与变化监听",
        ],
    }

    out = ROOT / "manifest.json"
    out.write_text(json.dumps(manifest, ensure_ascii=False, indent=2), encoding="utf-8")
    print("已生成", out)
    print(json.dumps(manifest, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
