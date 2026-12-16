#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
A股全景监测 · 一键发版脚本
==========================
把「改版本号 -> 编译 -> 签名 -> 传 GitHub Release -> 更新清单 -> 推送广播」
串成一条命令，避免手工步骤出错。

前置：
    pip install requests
    export GITHUB_TOKEN=ghp_xxx          # 上传 Release 用，不写入任何文件
    # 签名密钥：默认读 ~/.android/debug.keystore（密码 android）
    # 若用自有密钥，设置 RELEASE_KEYSTORE / RELEASE_KEYSTORE_PASS

用法：
    python3 release.py --version 3.3 \
        --changelog "新增功能A" --changelog "修复B" \
        --push-server http://你的服务器:8899

参数：
    --version        必填，versionName（如 3.3）；versionCode 自动 +1
    --changelog      可多次，更新日志
    --push-server    可选，推送服务地址；填了则发版后立即广播给在线 App
    --no-build --apk 可选，跳过编译，直接对现成 APK 签名发版
"""
import argparse
import hashlib
import json
import os
import re
import subprocess
import sys
from datetime import datetime
from pathlib import Path

try:
    import requests
except ImportError:
    sys.exit("[ERR] 请先 pip install requests")

ROOT = Path(__file__).parent
ANDROID = ROOT / "android"
BUILD_GRADLE = ANDROID / "app" / "build.gradle"
MANIFEST = ROOT / "ota-server" / "manifest.json"
RELEASES = ROOT / "releases"
OWNER, REPO = "RetroGBoy", "a-share-monitor"


def md5_of(p: Path) -> str:
    h = hashlib.md5()
    with open(p, "rb") as f:
        for c in iter(lambda: f.read(8192), b""):
            h.update(c)
    return h.hexdigest()


def find_sdk() -> Path:
    env = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if env:
        return Path(env)
    lp = ANDROID / "local.properties"
    if lp.exists():
        m = re.search(r"sdk\.dir=(.+)", lp.read_text())
        if m:
            return Path(m.group(1).strip())
    for p in (Path("/opt/android-sdk"), Path.home() / "Android" / "Sdk"):
        if p.exists():
            return p
    sys.exit("[ERR] 找不到 Android SDK，请设置 ANDROID_HOME")


def bump_version(version: str) -> tuple[int, int]:
    txt = BUILD_GRADLE.read_text()
    m = re.search(r"versionCode\s+(\d+)", txt)
    if not m:
        sys.exit("[ERR] build.gradle 中找不到 versionCode")
    old = int(m.group(1))
    new = old + 1
    txt = re.sub(r"versionCode\s+\d+", f"versionCode {new}", txt, count=1)
    txt = re.sub(r'versionName\s+"[^"]*"', f'versionName "{version}"', txt, count=1)
    BUILD_GRADLE.write_text(txt)
    return old, new


def run(cmd: list[str], cwd=None):
    print("[RUN]", " ".join(str(x) for x in cmd))
    subprocess.run([str(x) for x in cmd], check=True, cwd=cwd)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--version", required=True)
    ap.add_argument("--changelog", action="append", default=[])
    ap.add_argument("--push-server", default="")
    ap.add_argument("--no-build", action="store_true")
    ap.add_argument("--apk", default="")
    args = ap.parse_args()

    token = os.environ.get("GITHUB_TOKEN")
    if not token:
        sys.exit("[ERR] 请先 export GITHUB_TOKEN=ghp_xxx")

    old_code, new_code = bump_version(args.version)
    print(f"[INFO] versionCode {old_code} -> {new_code}, versionName={args.version}")

    sdk = find_sdk()
    bt = sorted((sdk / "build-tools").iterdir())[-1]
    zipalign, apksigner = bt / "zipalign", bt / "apksigner"

    if not args.no_build:
        run([ANDROID / "gradlew", "assembleRelease", "--no-daemon"], cwd=ANDROID)
        unsigned = ANDROID / "app/build/outputs/apk/release/app-release-unsigned.apk"
    else:
        if not args.apk:
            sys.exit("[ERR] --no-build 需同时指定 --apk")
        unsigned = Path(args.apk)

    RELEASES.mkdir(exist_ok=True)
    apk_name = f"A-share-monitor-v{args.version}.apk"
    final = RELEASES / apk_name
    aligned = Path("/tmp") / "ashare-aligned.apk"

    run([zipalign, "-f", "-p", "4", unsigned, aligned])
    ks = os.environ.get("RELEASE_KEYSTORE", str(Path.home() / ".android/debug.keystore"))
    kspass = os.environ.get("RELEASE_KEYSTORE_PASS", "android")
    run([apksigner, "sign", "--ks", ks,
         "--ks-pass", f"pass:{kspass}", "--key-pass", f"pass:{kspass}",
         "--v1-signing-enabled", "true", "--v2-signing-enabled", "true", aligned])
    aligned.replace(final)
    print(f"[OK] 签名完成: {final}")

    md5, size = md5_of(final), final.stat().st_size
    sess = requests.Session()
    sess.headers.update({"Authorization": f"Bearer {token}",
                         "Accept": "application/vnd.github+json"})

    tag = f"v{args.version}"
    r = sess.post(f"https://api.github.com/repos/{OWNER}/{REPO}/releases",
                  json={"tag_name": tag, "name": tag,
                        "body": "\n".join(args.changelog) or "版本更新",
                        "draft": False, "prerelease": False}, timeout=30)
    r.raise_for_status()
    rel = r.json()
    upload_url = rel["upload_url"].split("{")[0]

    r = sess.post(upload_url, params={"name": apk_name},
                  headers={"Content-Type": "application/vnd.android.package-archive"},
                  data=final.read_bytes(), timeout=180)
    r.raise_for_status()
    download_url = r.json()["browser_download_url"]
    print(f"[OK] Release 已发布: {download_url}")

    mf = json.loads(MANIFEST.read_text(encoding="utf-8"))
    mf.update({"apkVersion": args.version, "apkCode": new_code, "apkUrl": download_url,
               "apkMd5": md5, "apkSize": size,
               "changelog": args.changelog or mf.get("changelog", []),
               "publishedAt": datetime.now().strftime("%Y-%m-%d %H:%M:%S")})
    MANIFEST.write_text(json.dumps(mf, ensure_ascii=False, indent=2), encoding="utf-8")
    print("[OK] manifest 已更新")

    run(["git", "add", "android/app/build.gradle", "ota-server/manifest.json"], cwd=ROOT)
    run(["git", "commit", "-m", f"release: v{args.version} (code={new_code})"], cwd=ROOT)
    # 用 HEAD:main 兼容本地任意分支名（如 master），始终推到远端 main
    run(["git", "push", "origin", "HEAD:main"], cwd=ROOT)
    print("[OK] 已推送")

    if args.push_server:
        try:
            rr = requests.post(args.push_server.rstrip("/") + "/api/publish",
                               json={k: mf[k] for k in
                                     ("apkVersion", "apkCode", "apkUrl", "apkMd5", "apkSize", "changelog")},
                               timeout=15)
            print(f"[OK] 已广播给在线 App，送达 {rr.json().get('delivered', 0)} 个客户端")
        except Exception as e:
            print(f"[WARN] 广播失败（{e}），但清单已更新，App 下次检查仍可收到")
    print("\n[PASS] 发版完成")


if __name__ == "__main__":
    main()
