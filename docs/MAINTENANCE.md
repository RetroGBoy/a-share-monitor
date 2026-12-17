# A股全景监测 · 环境与维护手册

> 面向后期维护者：本手册记录本项目**真实使用的开发环境、工具链、代码结构、可替换点与发版流程**，所有内容均从仓库文件与本机命令实测整理，未做推测。
> 目的：换人、换模型、换数据源、升级依赖时，能按图索骥，不改坏数据链路与诚实性纪律。
> 最近核对：2026-12-17（v16 / code 16）

---

## 0. 一分钟认识这个项目

**原生 Android App（Kotlin + Jetpack Compose），无网页壳、无 Capacitor。** 作用是把 A 股的行情、资讯、公告、季节日历、政策归因、个股/组合策略聚合到一个离线可装、支持 GitHub OTA 升级的客户端里。

- 包名：`com.workbuddy.ashare.monitor`
- 仓库：`https://github.com/RetroGBoy/a-share-monitor`
- 下载页：`https://retrogboy.github.io/a-share-monitor/`
- 当前版本：v16 / versionCode 16
- 架构分层：`core`（数据/网络/存储/OCR/工具）→ `data/repository`（仓储）→ `domain`（分析/策略/指标/usecase）→ `feature`（Compose 页面）→ `ota`（升级）。依赖注入为手写的 `di/ServiceLocator.kt`。

---

## 1. 开发环境（实测版本）

| 项 | 版本 | 来源/说明 |
|---|---|---|
| JDK | **OpenJDK 21**（本机 Corretto 21.0.13.1 LTS） | `java -version`；Gradle JVM 21 |
| Gradle | **8.14.3** | `gradle/wrapper/gradle-wrapper.properties`（`gradle-8.14.3-all.zip`） |
| Android Gradle Plugin | **8.13.0** | root `build.gradle` classpath |
| Kotlin | **2.0.21** | root `build.gradle` + `kotlin_versions.gradle` |
| Compose Compiler Plugin | **2.0.21** | root `build.gradle` |
| Compose BOM | **2024.12.01** | `kotlin_versions.gradle` |
| minSdk / targetSdk / compileSdk | **24 / 36 / 36** | `variables.gradle` |
| Android SDK Build-Tools | **36.0.0**（本机装了 34/35/36，签名取最高） | `/opt/android-sdk/build-tools/` |
| Android SDK Platform | **android-36**（本机有 34/36） | `/opt/android-sdk/platforms/` |
| SDK 路径配置 | `sdk.dir=/opt/android-sdk` | `android/local.properties` |

**关键依赖版本**（`variables.gradle` / `kotlin_versions.gradle`）：
OkHttp 4.12.0 · Gson 2.11.0 · Kotlin Coroutines 1.9.0 · lifecycle 2.8.7 · Navigation 2.8.5 · WorkManager 2.9.1 · ML Kit text-recognition 16.0.1（+ chinese 16.0.1，离线打包）· JUnit 4.13.2 · Robolectric 4.13。

> 换依赖版本只改 `variables.gradle` / `kotlin_versions.gradle` 两个文件的 `ext` 块，不要在 `app/build.gradle` 里散写版本号。

---

## 2. 工具链（每个文件做什么）

### 2.1 构建与签名
| 工具 | 位置 | 作用 |
|---|---|---|
| Gradle Wrapper | `android/gradlew` | 编译，`./gradlew assembleRelease` / `./gradlew test` |
| 发布脚本 | `release.py` | 版本号 +1 → 编译 → zipalign → apksigner 签名 → 建 GitHub Release → 上传 APK → 更新 manifest → 提交推送 → 可选推送广播 |
| 签名密钥 | `~/.android/debug.keystore`（默认，密码 `android`） | 可用 `RELEASE_KEYSTORE` / `RELEASE_KEYSTORE_PASS` 指向自有密钥 |
| zipalign / apksigner | `$ANDROID_HOME/build-tools/36.0.0/` | 对齐 + V1/V2 签名 |

### 2.2 OTA 服务端（`ota-server/`）
| 脚本 | 作用 |
|---|---|
| `server.py` | 本地拉取式 OTA 服务（检查/下载/安装链路演示），默认 8899 端口 |
| `push_server.py` | aiohttp 服务，提供 `/manifest.json`、`/health`、`/apk/<file>` 与 WebSocket `/ws` 主动推送 |
| `gen_manifest.py` | 生成 manifest.json，自动算文件 MD5（避免手写校验出错） |
| `publish.py` | 读本地 APK → 算 MD5/大小 → 更新 manifest → 向在线 App 广播 |
| `test_push.py` | 端到端验证 WebSocket 推送链路 |
| `manifest.json` | **生产 OTA 清单**（App 从 GitHub raw 拉取此文件判定升级） |
| `deploy/install.sh` | systemd 一键安装/升级 OTA 推送服务（建 `ota` 系统用户、部署到 `/opt/a-share-monitor`、装 aiohttp/requests） |

> 生产 OTA 实际走 **GitHub raw + GitHub Releases**（见 `OtaProtocol.kt` 的 `DEFAULT_SERVER`），`push_server.py` 是可选的自建推送通道。原生 App 无 WebSocket 推送依赖也能正常检查升级。

### 2.3 回测与数据核验工具（仓库内 `backtest/`，已随源码入库）
| 脚本 | 作用 |
|---|---|
| `node_strategy.py` | 13 窗口 × 18 指数的历史倒推，样本内(≤2015)选优→样本外(≥2016)验证 |
| `excess_analysis.py` | 相对上证指数的超额收益 + t 检验 |
| `gen_node_strategies.py` | 旧版固化脚本（无去极值判据，保留供对照） |
| `finalize_node_strategies.py` | **当前权威固化脚本**：含去极值判据 dropBestP，从原始日线重算并写入 `static_data.json` 的 `nodeStrategies` |
| `verify/*.py` | 5 个核验脚本：联网比对新浪数据真伪、独立复算节点策略/月度统计、去极值逐年明细 |
| `data/*.json` | 18 个指数的新浪真实日线（1990–2026） |
| `node_report.json` / `excess_report.json` / `excess_report.json` | 中间结果 |

> `data/*.json` 为 18 个指数的新浪真实日线（约 8.6M，1990–2026），是策略复现的真实底稿，已随仓库入库。
> **维护提示**：所有脚本路径均相对脚本位置计算（无 `/workspace` 硬编码），clone 后可直接运行。换回测逻辑后，务必以 `finalize_node_strategies.py` 为唯一固化入口，脚本会自动把结果同步进 `android/app/src/main/assets/static_data.json`；核验脚本可随时重跑证明数据真实。

---

## 3. 数据链路（全部真实来源，勿改假数据）

| 数据 | 来源 | 代码位置 | 备注 |
|---|---|---|---|
| 滚动资讯 | 新浪滚动新闻 `feed.mix.sina.com.cn` | `core/network/DynamicFeedApi.kt` | 分类时"风险"优先于"政策" |
| 第三方实时行情 | 腾讯 `qt.gtimg.cn` / 新浪 `hq.sinajs.cn` | `core/network/ThirdPartyQuoteApi.kt` | 兜底行情源 |
| 个股/指数日线 | 新浪 `money.finance.sina.com.cn`（KLine） | `core/network/StockHistoryApi.kt` | 解析为 `[day,open,low,high,close,volume]` |
| 深交所一手行情 | 深交所 `www.szse.cn/api/market/ssjjhq` | `core/network/DynamicFeedApi.kt` | 一手信源 |
| 上交所行情云 | `yunhq.sse.com.cn:32042` | 网络层 | 一手信源 |
| 公告 | 巨潮 `www.cninfo.com.cn` | `core/network/DynamicFeedApi.kt` | URL/Referer/附件全 HTTPS |
| 静态知识/策略数据 | 本地 `assets/static_data.json` | `core/data/StaticRepo.kt` | 顶层 34 键；`nodeStrategies` 为节点策略 |

**信源分级纪律**（`domain/analysis/DecisionEngine.kt`，改动前务必读注释）：零证据判"分化"，确定性措辞必须满足"一手信源 + |score|≥2"，五维相互独立，防伪确定性。

---

## 4. 可替换点：换模型 / 换数据源 / 换知识（重点）

后期"换模型"通常指换掉某个**分析/策略逻辑**或 **OCR 模型**。下表列出每个可替换点、所在文件与安全替换步骤。

### 4.1 换「分析研判模型」——决策引擎
- 文件：`domain/analysis/DecisionEngine.kt`
- 关键函数：`decide(item)`、`judgeDimensions(text, region)`、`gradeSource(source)`、`regionOf(text)`
- 替换：改打分权重/关键词表/维度判定前，先跑 `DecisionEngineTest` + `DimensionIndependenceTest` + `RigorFixTest`，确保"零证据不判正面、五维不带分、确定性需一手"三条红线不破。

### 4.2 换「策略/择时模型」——策略引擎与组合
- 文件：`domain/strategy/StrategyEngine.kt`（`evaluate`）、`PortfolioStrategy.kt`（`aggregatePortfolioStrategies`）、`domain/indicator/Indicators.kt`（`compute` / `styleFrom`）、`usecase/GetStrategyUseCase.kt`、`GetPortfolioStrategyUseCase.kt`
- 替换：改指标阈值/仓位映射后，跑 `PortfolioStrategyTest` + `LeftStrategyRiskTest`。策略定位是"提高胜率参考"，任何输出不得变成确定性投资结论。

### 4.3 换「节点建仓策略模型」（含本次去极值判据）
- 数据：`assets/static_data.json` 的 `nodeStrategies`（字段 `grade` / `outP` / `dropBestP` / `robustRule`）
- 展示引擎：`domain/analysis/NodeStrategyEngine.kt`
- 生成源：`backtest/finalize_node_strategies.py`
- 替换：**必须三处同步**——① 改生成脚本判据 → ② 重跑脚本写回 `static_data.json` → ③ 必要时改 `NodeStrategyEngine.kt` 展示文案。测试 `NodeStrategyTest` 含硬判据"任何 STRONG 的 dropBestP 必须 <0.05"，防止降级被回退。

### 4.4 换「OCR 识别模型」
- 文件：`core/ocr/OcrEngine.kt`（ML Kit）、`HoldingParser.kt`（文本→持仓结构）
- 模型：`com.google.mlkit:text-recognition` + `text-recognition-chinese:16.0.1`，**模型随 APK 打包、离线可用、不依赖 GMS**
- 替换：换模型依赖版本改 `app/build.gradle`；换解析规则改 `HoldingParser.kt`，跑 `NetworkParsingIntegrationTest` 相关用例。

### 4.5 换「静态知识/日历/周期内容」
- 文件：`assets/static_data.json`（`windows` 季节窗口、`cycles` 周期、`waves` 康波、`factorMap` 因子、`axisMonths` 等）
- 注意：这些是标注来源的**定性知识**，不是统计数字；替换时保持 `src` 溯源字段，禁止写入无出处的假胜率/假概率。测试 `DataCompletenessTest` / `BacktestHonestyTest` 会把守。

### 4.6 换「OTA 后端 / 升级地址」
- 客户端配置：`OtaProtocol.kt` 的 `DEFAULT_SERVER`（默认 GitHub raw）、`GITHUB_HOST`；App 内也可在"系统中心 → OTA 服务器地址"临时改（自测用 `10.0.2.2` / 局域网 IP）
- 生产清单：`ota-server/manifest.json`（字段 `apkUrl` / `apkMd5` / `apkCode` / `changelog`）
- 换服务器：改 `DEFAULT_SERVER` 指向自建 `push_server.py` 地址即可；自建部署用 `deploy/install.sh`。

---

## 5. 发版 SOP（已验证，按此顺序）

当前生产采用 **GitHub raw + Releases** 方案，无需常驻服务器。完整发版一次（以 v16 为例）：

1. **改版本号**：`android/app/build.gradle` 的 `versionCode` / `versionName`。
   > 注意：`release.py` 内部会 `versionCode + 1`。若你已手工改好 code，用 `release.py` 会再加 1，导致 APK 与 manifest 不一致。**推荐**：要么让 `release.py` 全权 bump，要么手工改完后**不要**再跑它的 bump（跳过一键脚本、手工签名+上传）。
2. **编译**：`cd android && ./gradlew assembleRelease --no-daemon`
3. **校验产物数据**：检查 `app/build/intermediates/assets/release/mergeReleaseAssets/static_data.json` 里的关键字段（如 `nodeStrategies`）正确。
4. **签名**：用 `build-tools/36.0.0/zipalign` + `apksigner`（V1/V2），输出到 `releases/A-share-monitor-vX.apk`。
5. **发布 Release + 上传 APK**：在 GitHub 建 tag `vX`，上传 APK，拿到 `browser_download_url`。
6. **更新 `ota-server/manifest.json`**：`apkVersion` / `apkCode` / `apkUrl` / `apkMd5`（= Release APK 的真实 MD5）/ `apkSize` / `changelog`。
   > **坑**：MD5 必须以最终 Release 上那个 APK 为准。若用 `release.py`，它会二次 zipalign+签名，MD5 会变——以脚本写入 manifest 的为准，本地留存副本要对齐。
   > **坑**：`apkCode` 必须与 APK 内 `versionCode` 一致，否则老用户升级后会被反复提示更新（v16 曾踩坑已修）。
7. **更新下载页**：`docs/index.html` 的版本号、下载链接、MD5、changelog、JS 里的 MD5 常量。
8. **提交推送**：`git add/commit/push origin HEAD:main`。
9. **核验**：
   - `curl https://raw.githubusercontent.com/RetroGBoy/a-share-monitor/main/ota-server/manifest.json` 看 code/md5/url
   - 下载 Release APK 算 MD5，与 manifest 比对
   - `aapt dump badging` 看 APK 的 versionCode 与 manifest 一致
   - Pages 下载页约 30–40 秒后生效，轮询确认版本文案已更新

一键命令（若接受它自动 bump）：
```bash
export GITHUB_TOKEN=...   # 或从 git credential helper 取
cd a-share-monitor
python3 release.py --version 16 \
  --changelog "本次更新说明" \
  --no-build --apk releases/A-share-monitor-v16.apk
```

---

## 6. 测试与回测

**单测（双变体 debug/release，242 项，v21）**：
```bash
cd android && ./gradlew test
# 统计结果：app/build/test-results/testDebugUnitTest/*.xml 与 testReleaseUnitTest/*.xml
```
> 坑：不要用 `./gradlew test`（无变体后缀）跑 Compose 相关用例时需变体 classpath；实际 `./gradlew test` 会同时跑 debug+release，242×2 全绿即正常。

**观察仓纪律 / 周期尾数核验脚本（v20/v21 新增）**：
```bash
cd a-share-monitor/backtest
python3 verify_observation_position.py   # 7标的追高vs等回踩20日回测（联网拉新浪真实日线）
python3 verify_cycle_tail.py             # 周期尾数三假设验证 + 多指数位置分位交叉（用仓库底稿，无需联网）
# 结论见 docs/观察仓纪律_核验与落地.md、docs/周期尾数与规律综合_验证与落地.md
```

**数据真实性核验 / 策略复算**（仓库内 `backtest/`，已验证可移植、相对路径）：
```bash
cd a-share-monitor/backtest
python3 verify/verify_sina_online.py   # 16 指数 × 1023 交易日与新浪比对（联网）
python3 verify/verify_history.py       # 2016-2022 历史比对（联网）
python3 verify/independent_recalc.py   # 13 节点策略独立复算
python3 verify/recalc_monthstats.py    # 12 月统计复算
python3 verify/robust_audit.py         # 去极值逐年明细
python3 finalize_node_strategies.py    # 权威固化（改判据后用，自动写回 static_data.json）
```
> 依赖：`numpy`、`scipy`（`pip install numpy scipy`）。`finalize` 重跑是幂等的，不改判据时不会改动 static_data.json。

**数据纪律**（不可退让）：所有数据来自真实市场；策略是真实回测总结；节点是制度性事实规划；禁止杜撰/编造/失真。详见仓库/工作区文档 `A股全景监测_数据真实性与策略有效性复核报告.md`。

---

## 7. 关键坑位清单（血泪经验）

1. `static_data.json` 是**单行压缩格式**，写回必须 `json.dump(..., separators=(',',':'))`，否则 3000+ 行格式 diff 污染提交。
2. `node_strategies.json` 曾为独立 assets，后合并进 `static_data.json` 顶层键；引擎读 `StaticRepo.obj("nodeStrategies")`。
3. HTTPS-only：网络安全配置默认禁明文，仅 localhost/10.0.2.2 例外；`HttpsOnlyTest` 禁止明文 URL 回潮，改网络层别用 http。
4. 并发：`core/util/Concurrency.kt.mapConcurrent` 用 `async/awaitAll`；`PollGuard` 慢刷新拉长轮询；`AlertViewModel` 用 Mutex 防手动/自动刷新叠加。
5. minify+R8：依赖 `proguard-rules.pro` 的 Gson/Compose/WorkManager/ML Kit keep rules，新增 Gson 模型类要确认未被 shrink。
6. release 单测依赖 `ComposeTestActivity` 在 main sourceSet 且 Manifest 已声明，勿移回 debug-only。
7. OTA versionCode/MD5/下载链接三处一致性，见第 5 节坑位。

---

## 8. 文档索引

- `README.md` — 项目概览、数据原则、OTA 结论
- `docs/MAINTENANCE.md`（本文件）— **环境与维护手册**（换模型/换数据源/发版入口）
- `docs/反常识投资信号_理论论证.md` — 反常识信号理论链（Sell on the News/PEAD/反转）与证伪边界
- `docs/内容重要性分级与推送说明.md` — P0–P3 分级、C1–C4 判据、推送编排与开关说明
- `docs/散户生存实战体系_理论论证.md` — 5项散户实战技能（排雷/识假/逆向/仓位/心理）理论链与可落地边界
- `docs/散户生存实战体系_功能说明.md` — 5项技能在 App 的落地映射、数据来源（东方财富财报接口）与诚实边界
- `原生架构说明.md` — 原生架构说明
- `APK安装说明.md` — 安装指引
- `docs/A股全景监测_数据真实性与策略有效性复核报告.md` — 数据真伪核验与去极值修正证据链
- `docs/A股全景监测_节点建仓策略回测报告.md` — 节点建仓策略历史倒推与诚实边界
- `docs/A股全景监测_历史数据验证报告.md` — 月份效应/季节规律的历史验证
- `docs/A股全景监测_完整交接文档.md` — 从 v1 到 v16 的完整开发/发版交接

> 维护原则：**先验证再改**。任何模型/数据源/策略的替换，先跑对应测试与核验脚本，绿灯后再发版；结论宁可诚实标注边界，不可包装成确定性规律。
