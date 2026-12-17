# A股全景监测 · 完整交接文档（防断层）

> 目的：让任何接手者（人或 AI）在不依赖历史对话的前提下，完整理解本项目的**工作方式、代码结构、开发环境、数据链路、演进历史、已知决策与坑**，可无缝继续开发。
> 项目根：`/workspace/a-share-monitor`　GitHub：`https://github.com/RetroGBoy/a-share-monitor`　下载页：`https://retrogboy.github.io/a-share-monitor/`
> 生成日期：2026-12-17　当前生产版本：**v15（versionCode 15）**——节点建仓策略版（见第七节）
> 最近更新：v13（发布链路+安全加固前置）→ v14（HTTPS 安全加固）→ v15（节点建仓策略）

---

## 一、工作方式与思维顺序（最重要的"软知识"）

### 1.1 三条不可动摇的产品原则
1. **数据诚实**：一手优先，拿不到标缺失，绝不伪造、不用媒体二手冒充一手。
2. **动态化**：所有数据链路联网刷新，不用历史固定结论冒充实时。
3. **确定性输出**：给明确方向（正面/负面/分化），不给"中性待核查"模糊话术——但**确定性必须建立在方向证据上**，零证据判"分化"，绝不伪造极性。

### 1.2 正确的思维顺序（从可信到可用到可验证）
```
①数据从哪来（一手/第三方/缺失；可追溯）
 → ②数据是真的吗（跨源核对、字段校验、时间戳）
 → ③基于数据算出什么（指标/引擎，逻辑可解释）
 → ④结论经得起检验吗（回测+样本外+显著性）
 → ⑤怎么呈现才不误导（确定性措辞的边界、局限声明）
 → ⑥用户能否快速用（延迟、交互、信息层级）
 → ⑦出问题能否验证和回滚（测试、TDD、版本）
```
**铁律**：跳过④直接到⑤会产生金融上危险的伪确定性。任何"确定方向"输出都要问：证据在哪？信源几级？样本外成立吗？

### 1.3 开发纪律（本次强化）
- **TDD 红→绿→回归**：每个问题先写失败测试复现，再改代码，再全量回归。本次所有 P0/P1 修复都遵循此流程。
- **领域与 Android 解耦**：`domain/*` 纯 Kotlin，可 JVM 单测，不依赖 Android/网络；网络解析写成纯函数。
- **每笔改动留测试**：本次新增 43 项测试（109→152），覆盖决策严谨性、并发、轮询、维度独立、组合策略、网络报文解析等。

---

## 二、开发环境（可复现）

| 项 | 版本/位置 |
|---|---|
| OS | Ubuntu 22.04 linux/amd64（沙箱，有网） |
| JDK | Amazon Corretto 21（`/root/.sdkman/candidates/java/21.0.13.1.2-amzn`） |
| Gradle | 8.14.3（wrapper，`gradle-8.14.3-all.zip`） |
| Kotlin | 2.0.21（含 Compose 编译器插件） |
| Android SDK | `/opt/android-sdk`；build-tools 34/35/36（签名用 36.0.0） |
| compileSdk / targetSdk / minSdk | 36 / 36 / 24 |
| Python | 3.11（numpy、scipy 已装，用于回测验证） |
| 签名密钥 | `~/.android/debug.keystore`，密码 `android`（debug 签名，v2/v3） |
| 网络数据源 | 新浪财经（滚动新闻/个股日线）、腾讯财经（行情兜底）、巨潮资讯（法定公告）、上交所行情云 `yunhq.sse.com.cn:32042` |

---

## 三、构建 / 测试 / 发布命令

```bash
cd /workspace/a-share-monitor/android
./gradlew testDebugUnitTest     # debug 单测
./gradlew testReleaseUnitTest   # release 单测（ComposeTestActivity 已在 main sourceSet）
./gradlew assembleRelease       # 生成未签名 APK → app/build/outputs/apk/release/
# 本地签名（签名方案与已发布版一致：v1=false, v2/v3=true）
BT=/opt/android-sdk/build-tools/36.0.0
$BT/zipalign -f -p 4 app/build/outputs/apk/release/app-release-unsigned.apk /tmp/aligned.apk
$BT/apksigner sign --ks ~/.android/debug.keystore --ks-pass pass:android --key-pass pass:android \
  --v1-signing-enabled true --v2-signing-enabled true /tmp/aligned.apk
$BT/apksigner verify --verbose /tmp/aligned.apk
# 对外发版（需 GITHUB_TOKEN；会 bump 版本+上传 Release+更新 manifest+Pages）
python3 release.py --version 13 --changelog "..." --push-server http://服务器:8899
```

> 注意：`test`（无变体后缀）会因 ComposeRenderTest 引用问题失败，**必须用带变体的 `testXxxUnitTest`**。已通过把 `ComposeTestActivity` 移到 `src/main` + 主 Manifest 声明修复了双变体编译。

---

## 四、代码结构（模块地图）

```
android/app/src/main/java/com/workbuddy/ashare/monitor/
├── MainActivity.kt / feature/shell/AppShell.kt   # 入口 + 导航骨架
├── core/
│   ├── model/          # 纯数据类：Models.kt（策略/指数）、PortfolioModels.kt（持仓）、FeedModels.kt
│   ├── network/        # SseApi(上交单一手) / ThirdPartyQuoteApi(腾讯新浪行情) / DynamicFeedApi(新闻公告) /
│   │                   #   StockHistoryApi(个股日线-新浪) / SseApi(长连接)
│   ├── data/StaticRepo.kt + assets/static_data.json  # 静态规律数据（月度胜率/季节窗口/回测统计等）
│   ├── ocr/            # OcrEngine(ML Kit中文) + HoldingParser(持仓解析)
│   ├── storage/AppPrefs.kt   # SharedPreferences JSON 持久化 + 刷新间隔 clamp
│   ├── util/           # Format / TradingTime / Concurrency(mapConcurrent) / PollGuard
│   └── designsystem/   # FinTheme / 通用组件(FinColors/SectionCard/按钮等)
├── data/repository/    # MarketRepository(指数) / HoldingRepository(持仓+行情+公告) / FeedRepository(资讯)
├── domain/
│   ├── analysis/       # DecisionEngine / AnalysisEngine / MonthlyRiskEngine / SeasonExplainEngine /
│   │                   #   CycleIndustryEngine / AuthorityCalendar（全部纯逻辑）
│   ├── indicator/Indicators.kt      # 日线→指标（MA/量比/位置/ATR）
│   ├── strategy/       # StrategyEngine(五维打分) / Adapter(参与者适配) / PortfolioStrategy(持仓聚合)
│   ├── calc/Analytics.kt            # 情境评估/季节窗口/板块打分
│   └── usecase/        # GetStrategyUseCase(大盘策略) / GetPortfolioStrategyUseCase(持仓组合策略)
├── feature/            # 13 个 Compose 模块：portfolio/alert/calendar/policy/strategy/review/...
│   └── 每个模块 = XxxScreen.kt + XxxViewModel.kt（StateFlow）
├── ota/                # OtaManager / OtaProtocol / OtaCheckWorker / OtaPushManager / BootReceiver / Notifier
└── di/ServiceLocator.kt  # 轻量单例容器，集中构造
```

**关键数据流**：
- 指数：`MarketRepository.refreshIndices()` → `SseApi.snapshot` ×6 **并发**（mapConcurrent）→ 失败标 `missingCount`，UI 显示"N/6 完整"。
- 持仓行情：`HoldingRepository.quotes()` 并发 → 一手(沪sh/深sz)→第三方(腾讯/新浪)→缺失，逐条标注 source。
- 资讯：`DynamicFeedApi.fetchAll()` 4 源**并发** → 新浪滚动新闻 + 巨潮关键词公告 → `FeedRepository` → `linkFeedToHoldings` 只展示与持仓相关。
- 策略（大盘）：`GetStrategyUseCase` → 上证日线 + 4 风格指数并发 → `Indicators.compute` → `StrategyEngine.evaluate`。
- 策略（持仓）：`GetPortfolioStrategyUseCase` → 每只持仓并发抓新浪个股日线 → 逐票评估 → `aggregatePortfolioStrategies`（木桶效应取最保守档）→ 组合仓位建议。

---

## 五、数据可信度真相（回测验证结论，详见《历史数据验证报告》）

- App 内置回测数字**真实**：用新浪 8786 根真实日线独立复现，12 月胜率/均值、4 策略、相关系数、分年代稳定性全部吻合。
- **但解释有坑**（已在 static_data.json 加诚实标注字段 + ReviewScreen 展示）：
  - `corrSpringYear=0.428` 是"部分是整体"的机械相关；剔除 2 月本身后 0.221/p=0.20 不显著，**非预测因子**。
  - 月份效应样本外失效（前期最佳月后续排名 9/12、6/12、10/12），数据挖掘偏差。
  - 全年均值 18.21% 被早期暴涨扭曲（中位数 5.68%、2011-2026 均值 3.20%）。
  - 策略引擎方向判断统计显著（p<0.0001），但超额集中早期市场，2011-2026 区分度 p=0.38 不显著。
- 结论：工具是**提高胜率的决策参考，非确定性择时系统**。

---

## 六、OTA / 部署

- 三层保障：L1 WebSocket 推送（需常驻服务器）/ L2 启动检查 manifest / L3 WorkManager 每 6 小时兜底。
- manifest：`ota-server/manifest.json`，含 apkUrl/apkMd5/apkSize/changelog；sequence 去重 + versionCode 比较。
- 下载页：`retrogboy.github.io/a-share-monitor/`；APK 走 GitHub Releases 静态分发（仓库必须 public）。
- 客户端安装权限：`REQUEST_INSTALL_PACKAGES` + FileProvider；Android 不允许第三方静默安装，最终需用户点一次安装。
- 部署脚本：`deploy/install.sh`、`ota-server/{push_server,server,publish}.py`。

---

## 七、演进历史与本次（2026-12-17）增强

| 版本 | 关键内容 |
|---|---|
| v3.2→v9 | 原生架构确立、仪表盘+决策树、OTA 改 GitHub、暗夜流金主题、名称/隔日行情修复 |
| v10 | OTA 下载安装按钮、第三方真实行情兜底、周期产业引擎、量能资金结构 |
| v11 | 数据链路全动态化、月度重大事项持仓关联、分析报告移至持仓底部 |
| v12 | 确定性方向决策引擎、日历重排、季节窗口专业解读（109 测试） |
| v12 增强 | 金融严谨性/策略接入持仓/工程健壮性（见下方清单，152 测试） |
| v13 | 首发正式 OTA 版：源码严谨性增强对外发布（154 测试） |
| v14 | 传输安全加固：巨潮公告改 HTTPS、默认禁明文流量、HTTPS 守护测试（154 测试） |
| **v15（当前）** | **节点建仓策略**：13 季节窗口历史倒推回测，策略展示到日历节点目录（159 测试） |

### 本次增强清单（全部 TDD 红→绿→回归）
**金融严谨性**
1. 决策引擎：零方向证据从"强行判正面"改为判"分化"；确定性措辞需"一手 AND |score|≥2"双门槛。
2. 五维独立化：每维只用本维度关键词，消除"同一利好词被数五次"的维度幻觉，可呈现"业务正/基本面负"张力。
3. "超跌左侧"子策略：回测次日 -0.157%/胜率44%（全状态最差），仓位下调至 0-2 成观察 + 实验性标注。
4. 回测页诚实标注：伪相关/样本外失效/基准扭曲/策略边界/左侧纠偏，逐条展示。

**决策质量**
5. 策略接入持仓：新增 `GetPortfolioStrategyUseCase` + `PortfolioStrategy` 聚合（木桶效应取最保守档），持仓页展示逐票结论；个股日线来自新浪并标注"第三方真实行情"。

**工程健壮性**
6. 批量请求并发化：`mapConcurrent`（async/awaitAll）接入 4 处串行点；行情超时 12/15s→5/8s。
7. 轮询防叠加：`PollGuard` + Mutex + await 完成再 delay。
8. release 变体单测编译修复（ComposeTestActivity 移到 main）。
9. 开启 release minify + 完整 keep rules（Gson/Compose/WorkManager/ML Kit/OTA）。
10. 行情缺失显式化："N/6 完整 / M 项缺失"。
11. 手动录入改空白表单（移除写死的 510300 示例）。
12. 新闻分类修正："证监会立案调查"归风险（风险优先于政策）。
13. 网络报文解析集成测试：腾讯/新浪行情、新浪新闻 HTML 清洗、巨潮公告、字段漂移、畸形 JSON。
14. README 更新到 v12 真实状态。

### v13/v14/v15 追加（2026-12-17 下午）
**v14 安全加固（TDD）**
15. 巨潮 CNINFO_QUERY / 附件 URL / Referer 共 6 处 http→https（实测服务端支持）；network_security_config 默认 cleartextTrafficPermitted=false（仅 localhost/10.0.2.2 调试例外），移除 Manifest 全局 usesCleartextTraffic。
16. 新增 `HttpsOnlyTest` 架构守护测试（2 项），扫描网络层禁止明文 URL 回潮。

**v15 节点建仓策略（TDD）**
17. 严谨历史倒推回测：18 个真实宽基/行业指数（新浪日线，更新至 2026-12-17），13 季节窗口定义建仓→平仓窗口，以上证为基准算超额，样本内(≤2015)选优→样本外(≥2016)验证+t 检验。复现脚本在 `/workspace/node_backtest/`。
18. 诚实结论：仅 w9(创业板,outP=0.016,去极值p=0.034) 经得起去极值检验为 STRONG；w5(中证500,outP=0.048) 因去最好一年后 p=0.098 失效，已由 STRONG 降为 MODERATE（压线显著的过度宣称修正）；其余多为样本内过拟合、样本外衰减。2026-12-17 完成全库数据真实性复核：18 指数与新浪实时接口逐点核验一致、13 节点策略与 12 月统计独立复算全部吻合、无杜撰假数字，详见 `A股全景监测_数据真实性与策略有效性复核报告.md`。
19. 数据固化 `static_data.json` 顶层键 `nodeStrategies`（34 个顶层键）；新增 `domain/analysis/NodeStrategyEngine.kt` 生成方向明确+证据强度分级(STRONG/MODERATE/WEAK)文本。
20. UI：`CalendarScreen` 季节窗口节点展开区新增「节点建仓策略」区块（建仓窗口/板块/样本内外超额/强度标签/诚实边界）。
21. 新增 `NodeStrategyTest`（5 项）+ 更新静态键数断言；测试总数 **159**。

> **坑**：`static_data.json` 原本是单行压缩格式，修改后必须用 `json.dump(..., separators=(',',':'))` 写回，否则 3000+ 行格式化 diff 污染提交。
> **坑**：`node_strategies.json` 曾作为独立 assets 文件，后合并进 `static_data.json` 顶层键；引擎读 `StaticRepo.obj("nodeStrategies")`。

---

## 八、已知坑 / 注意事项（接手必读）

1. **`./gradlew test` 会失败**：必须用 `testDebugUnitTest` / `testReleaseUnitTest`。
2. **上交所行情云只对沪市代码有效**：`SseApi.dayK/stockSnapshot` 用于指数和沪市；深市/北交所个股走 `ThirdPartyQuoteApi` / `StockHistoryApi`。
3. **`000001` 歧义**：深市平安银行与上证指数同码，`stockSnapshot` 有"返回 code 必须匹配 + 名称不含指数"双重校验，勿绕过。
4. **新浪个股日线 scale=240 是日线**；GBK 编码由 OkHttp `.string()` 按响应头处理；解析用纯函数 `parseSinaKline`。
5. **ML Kit 两个依赖都要**：`text-recognition`（API）+ `text-recognition-chinese`（中文模型），**不是冗余，勿删**（曾误判）。
6. **minify 已开启**：新增 Gson 数据类/反射类必须在 `core.model.**`（已 keep），否则混淆后反序列化失效。
7. **静态数据改了要同步**：`assets/static_data.json` 是源，`build/intermediates/assets/*/merge*Assets/` 是构建产物（gradle 会重新 merge）。
8. **发版会 bump 版本**：`release.py` 改 build.gradle 版本号 + 上传 GitHub + 更新 manifest。本地验证不要跑它，用手动签名。
9. **回测脚本**：`/workspace/backtest_verify/{verify,deep_verify}.py`（依赖 numpy/scipy），数据 `sh000001_daily.json` 来自新浪真实日线，可复跑验证报告数字。
10. **确定性措辞边界**：用户要"确定方向"，但专业的确定方向必须建立在方向证据上——这是项目反复强调的立场，改动决策引擎时务必守住。

---

## 九、接手后的第一件事（快速自检）
```bash
cd /workspace/a-share-monitor/android
./gradlew testDebugUnitTest testReleaseUnitTest --offline   # 159 项应全绿（v15）
./gradlew assembleRelease --offline                          # release 构建应成功（minify）
```
若全绿，说明环境正常、代码完整，可继续开发。
