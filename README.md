# A股全景监测 · 原生 Android 版

> **仓库**：https://github.com/RetroGBoy/a-share-monitor
> **APK 下载**：https://github.com/RetroGBoy/a-share-monitor/releases/download/v3.2-native-push/A-share-monitor-v3.2.apk
> **当前版本**：v3.2-native-push（versionCode=5）

纯原生 Kotlin + Jetpack Compose（Material 3）实现的财经监测 APK，**无 WebView、无 Capacitor**。覆盖 13 大模块：实时行情、预警、财经日历、个股体检、政策归因、板块/产业筛选、策略引擎、康波周期、系统中心等。

## 数据原则

- 行情使用交易所一手源（上交所行情云 `yunhq.sse.com.cn`），策略基于**实时数据**推断，不做历史数据论断。
- 拿不到的数据明确标注缺失，不使用媒体二次加工数据。
- 静态规律数据固化在 `android/app/src/main/assets/static_data.json`。

## 目录结构

```
.
├── android/            # 原生 Android 工程（Gradle / Kotlin / Compose）
│   └── app/src/main/
│       ├── java/.../ota/    # OTA：长连接推送 + 定时兜底 + 通知 + 设备识别
│       ├── java/.../feature/# 13 个功能模块 (Compose)
│       └── assets/static_data.json
├── ota-server/          # OTA 服务：HTTP 分发 + WebSocket 主动推送
│   ├── push_server.py   # aiohttp：manifest / ws / publish / 静态分发
│   ├── publish.py       # 发布脚本：算 MD5 -> 更新清单 -> 广播
│   ├── server.py        # 轻量拉取式兜底服务（标准库，无依赖）
│   ├── test_push.py     # 端到端推送链路自测
│   └── manifest.json    # 版本清单（版本号与 APK 对齐）
├── releases/            # 本地暂存已签名 APK（不入库，走 GitHub Releases）
├── 原生架构说明.md
└── APK安装说明.md
```

## 本地构建

```bash
cd android
./gradlew assembleRelease           # 生成未签名 APK
# 对齐 + 签名（自有 keystore）
zipalign -f -p 4 app/build/outputs/apk/release/app-release-unsigned.apk aligned.apk
apksigner sign --ks <your.keystore> aligned.apk
```

## 测试

```bash
cd android
./gradlew testDebugUnitTest
# 当前：26 个测试（12 领域 + 9 Compose 渲染 + 5 OTA 协议）全通过
```

---

## 真实实时 OTA：能不能、怎么做

### 结论先行

**能实现"服务端发布 → App 秒级收到提醒 → 自动下载校验 → 弹安装确认"这一真实链路**，但有两个 Android/GitHub 的硬边界必须清楚：

1. **Android 禁止第三方应用静默安装**。无论推送多实时，最终安装都要用户点一次"安装"（系统签名/root 设备例外）。应用商店能做到静默更新，靠的是系统签名特权，普通 APK 拿不到。
2. **GitHub 只能做静态分发，跑不了 WebSocket**。所以：APK 和清单放 GitHub Releases / Pages；**推送服务需要一台常驻服务器**（云主机 / 常在线的机器）。没有常驻服务器时，退化为"启动检查 + 每 6 小时轮询"，依然可用，只是非秒级。

### 三层保障（已实现）

| 层 | 机制 | 实时性 |
|----|------|--------|
| L1 长连接推送 | App 启动时建立 WebSocket 到 `ws://<server>/ws`，服务端 `POST /api/publish` 立即广播 | 秒级（需常驻服务 + App 在前台/后台未被杀） |
| L2 启动检查 | 每次冷启动拉 `manifest.json` 对比 `versionCode` | 每次打开 App |
| L3 定时兜底 | WorkManager 每 6 小时联网检查下载 | 周期级，弥补长连接被系统杀掉 |

sequence 去重 + versionCode 比较，避免重复下载。下载后 MD5 校验，失败不安装、下次重试。

### 部署步骤

**1. 起推送服务（常驻服务器）**

```bash
cd ota-server
pip install aiohttp
nohup python3 push_server.py --host 0.0.0.0 --port 8899 > push.log 2>&1 &
```

**2. APK 放 GitHub Releases（本仓库已完成）**

APK 已上传为 Release `v3.2-native-push`，公开直链：
`https://github.com/RetroGBoy/a-share-monitor/releases/download/v3.2-native-push/A-share-monitor-v3.2.apk`

> ⚠️ 仓库必须设为 **public**——私有仓库的 Release 直链会返回 404，App 无法匿名下载更新。
> 发新版时：上传新 APK 到新 Release，再用 `publish.py` 更新清单并广播。

**3. 修正清单（本仓库已完成）**

`ota-server/manifest.json` 的 `apkUrl` 已指向上述真实直链，`apkMd5`/`apkSize` 与新 APK 对齐。

**4. App 端设置**

系统中心 → 服务器地址填 `http(s)://<你的服务器>:8899`，打开"实时推送"开关。模拟器中填 `http://10.0.2.2:8899`。

**5. 发布新版本**

```bash
python3 publish.py --apk /path/to/new.apk \
  --url <GitHub Releases 直链> --version 3.3 --code 6 \
  --server http://<你的服务器>:8899 --changelog "新增功能" --changelog "修复问题"
```

会更新 `manifest.json` 并向所有在线 App 广播；App 收到后自动下载、校验、弹安装确认。

### 验证

```bash
python3 test_push.py     # 连接 -> hello -> publish -> 收到 update 端到端自测
```

### HTTPS 建议

公网部署务必套 HTTPS/Nginx 反向代理，App 端填 `https://` 地址会自动用 `wss://` 长连接。明文 HTTP 仅适合内网/模拟器调试。
