package com.workbuddy.ashare.monitor.feature.portfolio

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.workbuddy.ashare.monitor.core.model.ChainLink
import com.workbuddy.ashare.monitor.core.model.CompanyNotice
import com.workbuddy.ashare.monitor.core.model.FeedItem
import com.workbuddy.ashare.monitor.core.model.Holding
import com.workbuddy.ashare.monitor.core.model.HoldingQuote
import com.workbuddy.ashare.monitor.core.model.ImpactAnalysis
import com.workbuddy.ashare.monitor.core.model.MonthlyEvent
import com.workbuddy.ashare.monitor.core.model.StrategyResult
import com.workbuddy.ashare.monitor.core.ocr.OcrEngine
import com.workbuddy.ashare.monitor.core.ocr.parseHoldingsFromText
import com.workbuddy.ashare.monitor.data.repository.HoldingRepository
import com.workbuddy.ashare.monitor.di.ServiceLocator
import com.workbuddy.ashare.monitor.domain.analysis.analyzeHoldingsLinked
import com.workbuddy.ashare.monitor.domain.analysis.screenChains
import com.workbuddy.ashare.monitor.domain.analysis.tagHoldings
import com.workbuddy.ashare.monitor.domain.analysis.analyzeVolumeFund
import com.workbuddy.ashare.monitor.domain.analysis.VolumeFundAnalysis
import com.workbuddy.ashare.monitor.domain.analysis.linkFeedToHoldings
import com.workbuddy.ashare.monitor.domain.analysis.groupByMonth
import com.workbuddy.ashare.monitor.domain.analysis.assessEvent
import com.workbuddy.ashare.monitor.domain.analysis.boardsByCycle
import com.workbuddy.ashare.monitor.domain.analysis.CycleBoard
import com.workbuddy.ashare.monitor.domain.analysis.screenCoreStocks
import com.workbuddy.ashare.monitor.domain.analysis.CoreStock
import com.workbuddy.ashare.monitor.domain.analysis.FinancialLandmineEngine
import com.workbuddy.ashare.monitor.domain.analysis.LandmineVerdict
import com.workbuddy.ashare.monitor.domain.analysis.TechnicalFakeEngine
import com.workbuddy.ashare.monitor.domain.analysis.FakeSignalVerdict
import com.workbuddy.ashare.monitor.domain.analysis.ObservationWatchlistEngine
import com.workbuddy.ashare.monitor.domain.analysis.WatchVerdict
import com.workbuddy.ashare.monitor.core.network.FinancialReportApi
import com.workbuddy.ashare.monitor.core.network.StockHistoryApi
import com.workbuddy.ashare.monitor.domain.indicator.Indicators
import com.workbuddy.ashare.monitor.domain.strategy.PortfolioStrategyResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class PortfolioUiState(
    val holdings: List<Holding> = emptyList(),
    val quotes: Map<String, HoldingQuote> = emptyMap(),
    val quotesLoading: Boolean = false,
    val notices: Map<String, List<CompanyNotice>> = emptyMap(),
    val noticesLoading: Boolean = false,
    // OCR 导入
    val ocrRunning: Boolean = false,
    val ocrRawText: String = "",
    val candidates: List<Holding> = emptyList(),
    // 影响分析
    val policyInput: String = "",
    val analyses: List<ImpactAnalysis> = emptyList(),
    val analysisRunning: Boolean = false,
    // 产业链筛选
    val chainLens: String = "全部",
    val chainKeyword: String = "",
    val chainResults: List<ChainLink> = emptyList(),
    // 关联标签
    val holdingTags: Map<String, List<String>> = emptyMap(),
    // 决策树后台：实时策略引擎输出（市场环境判定）
    val strategy: StrategyResult? = null,
    val strategyLoading: Boolean = false,
    // 持仓组合策略（逐票评估 + 聚合），基于用户实际持仓而非只看大盘
    val portfolioStrategy: PortfolioStrategyResult? = null,
    // 分析报告（持仓页底部）
    val cycleType: String = "全部",
    val corePosition: String = "全部",
    val cycleBoards: List<CycleBoard> = emptyList(),
    val coreStocks: List<CoreStock> = emptyList(),
    val volumeFund: VolumeFundAnalysis? = null,
    // 动态资讯与月度重大事项（实时刷新）
    val feed: List<FeedItem> = emptyList(),
    val feedCategory: String = "全部",
    val monthlyEvents: List<MonthlyEvent> = emptyList(),
    val feedLoading: Boolean = false,
    val feedAsOf: String = "",
    // 散户实战：财报排雷 + 技术识假（按需联网诊断）
    val stockDiagnosis: Map<String, StockDiagnosis> = emptyMap(),
    val diagnosingCode: String? = null,
    // 观察仓建仓纪律：真实日线(位置/连板) + 财报(业绩确认/排雷) → 确定性裁定
    val watchInput: String = "",
    val watchVerdict: WatchVerdict? = null,
    val watchLoading: Boolean = false,
    val message: String? = null
)

/** 单只个股的实战诊断结果（真实数据 + 诚实边界）。 */
data class StockDiagnosis(
    val code: String,
    val name: String,
    val landmine: LandmineVerdict?,
    val fakeSignal: FakeSignalVerdict?,
    val asOf: String = "",
    val error: String = ""
)

class PortfolioViewModel : ViewModel() {
    private val repo: HoldingRepository = ServiceLocator.holdingRepository()
    private val feedRepo = ServiceLocator.feedRepository()
    private val strategyUseCase = ServiceLocator.strategyUseCase()
    private val portfolioStrategyUseCase = ServiceLocator.portfolioStrategyUseCase()

    private val _ui = MutableStateFlow(PortfolioUiState(holdings = repo.loadHoldings()))
    val ui: StateFlow<PortfolioUiState> = _ui

    init {
        refreshQuotes()
        refreshTags()
        loadStrategy()
        buildAnalysis()   // 分析报告（周期产业/核心标的/量能资金）
        refreshFeed()     // 数据链路动态化：进入即拉取实时资讯与重大事项
    }

    /** 决策树起点：拉取指数一手日线 → 策略引擎 → 市场环境；再对持仓逐票评估聚合成组合策略。 */
    fun loadStrategy() {
        _ui.value = _ui.value.copy(strategyLoading = true)
        viewModelScope.launch {
            strategyUseCase().onSuccess { market ->
                _ui.value = _ui.value.copy(strategy = market, strategyLoading = false,
                    volumeFund = analyzeVolumeFund(market.indicators))
                // 持仓组合策略：基于用户实际持仓个股（第三方真实日线，逐票标注），大盘为背景
                portfolioStrategyUseCase(repo.loadHoldings(), market).onSuccess { agg ->
                    _ui.value = _ui.value.copy(portfolioStrategy = agg)
                }
            }.onFailure { _ui.value = _ui.value.copy(strategyLoading = false) }
        }
    }

    // ---------- 分析报告（持仓页底部） ----------
    fun setCycleType(t: String) {
        _ui.value = _ui.value.copy(cycleType = t)
        buildAnalysis()
    }

    fun setCorePosition(p: String) {
        _ui.value = _ui.value.copy(corePosition = p)
        buildAnalysis()
    }

    private fun buildAnalysis() {
        val st = _ui.value
        _ui.value = _ui.value.copy(
            cycleBoards = boardsByCycle(st.cycleType),
            coreStocks = screenCoreStocks(st.corePosition)
        )
    }

    // ---------- 动态资讯与月度重大事项（实时刷新） ----------
    fun refreshFeed() {
        _ui.value = _ui.value.copy(feedLoading = true)
        viewModelScope.launch {
            feedRepo.refresh()
                .onSuccess { raw ->
                    val linked = linkFeedToHoldings(raw, repo.loadHoldings())
                    // 月度重大事项只展示与持仓相关的条目
                    val relevant = linked.filter { it.linked }
                    val filtered = if (_ui.value.feedCategory == "全部") relevant
                        else relevant.filter { it.category == _ui.value.feedCategory }
                    _ui.value = _ui.value.copy(
                        feed = linked,
                        monthlyEvents = groupByMonth(filtered),
                        feedLoading = false,
                        feedAsOf = com.workbuddy.ashare.monitor.core.util.Format.nowStamp()
                    )
                }
                .onFailure {
                    // 抓取失败时仍展示上次缓存的相关条目，标注刷新失败（数据链路诚实）
                    val cached = feedRepo.cached()
                    val relevant = linkFeedToHoldings(cached, repo.loadHoldings()).filter { it.linked }
                    _ui.value = _ui.value.copy(feedLoading = false, feed = cached,
                        monthlyEvents = groupByMonth(relevant),
                        message = "动态资讯刷新失败，展示上次结果：${it.message ?: "未知"}")
                }
        }
    }

    /**
     * 散户实战诊断：联网拉真实财报(东方财富) + 日线(新浪)，做财报排雷与技术识假。
     * 全部数据标注来源；失败时明确 error，不编造。
     */
    fun diagnoseStock(code: String) {
        _ui.value = _ui.value.copy(diagnosingCode = code)
        viewModelScope.launch {
            var landmine: LandmineVerdict? = null
            var fake: FakeSignalVerdict? = null
            var name = code
            val errs = mutableListOf<String>()
            // 财报排雷
            val fin = FinancialReportApi.fetch(code)
            if (fin != null) {
                name = fin.name.ifBlank { code }
                landmine = FinancialLandmineEngine.screen(fin)
            } else {
                errs.add("财报数据获取失败")
            }
            // 技术识假（真实日线）
            val kline = StockHistoryApi.dayK(code, datalen = 140)
            if (kline != null && kline.size >= 61) {
                val ind = Indicators.compute(kline)
                val divergence = TechnicalFakeEngine.detectMacdTopDivergence(kline)
                if (ind != null) {
                    fake = TechnicalFakeEngine.evaluate(
                        pos60 = ind.pos60,
                        macdTopDivergence = divergence,
                        volRatio = ind.volRatio,
                        maTurningDown = !ind.maBull && ind.price < ind.ma20
                    )
                }
            } else {
                errs.add("日线数据不足")
            }
            val d = StockDiagnosis(
                code = code, name = name, landmine = landmine, fakeSignal = fake,
                asOf = com.workbuddy.ashare.monitor.core.util.Format.nowStamp(),
                error = errs.joinToString("；")
            )
            _ui.value = _ui.value.copy(
                stockDiagnosis = _ui.value.stockDiagnosis + (code to d),
                diagnosingCode = null
            )
        }
    }

    // ---------- 观察仓建仓纪律（真实数据 → 确定性裁定，不荐股） ----------
    fun setWatchInput(s: String) { _ui.value = _ui.value.copy(watchInput = s) }

    /**
     * 对候选代码评估观察仓：拉真实日线算位置/连板、真实财报算业绩确认+排雷，
     * 组装客观候选后由引擎裁定。数据缺失如实标注，不编造。
     * @param pureTheme 是否纯题材/概念（含公司已澄清"无相关业务"），由用户据实勾选（无法从行情判定）。
     * @param isEtf 是否 ETF（代码 51/56/58/15/16 开头的场内基金）。
     */
    fun evaluateWatch(code: String, pureTheme: Boolean = false, isEtf: Boolean = false) {
        val c = code.trim()
        if (c.length < 6) {
            _ui.value = _ui.value.copy(message = "请输入 6 位证券代码")
            return
        }
        _ui.value = _ui.value.copy(watchLoading = true, message = null)
        viewModelScope.launch {
            val kline = StockHistoryApi.dayK(c, datalen = 130)
            val fin = FinancialReportApi.fetch(c)
            if (kline == null || kline.size < 2) {
                _ui.value = _ui.value.copy(watchLoading = false, message = "日线数据获取失败，无法评估位置，请检查代码或稍后重试")
                return@launch
            }
            val pos = ObservationWatchlistEngine.positionFromKline(kline)
            val earn = fin?.let { ObservationWatchlistEngine.earningsConfirmed(it) } ?: false
            val landmineLevel = fin?.let {
                ObservationWatchlistEngine.landmineLevel(FinancialLandmineEngine.screen(it))
            } ?: "数据不足"
            val candidate = com.workbuddy.ashare.monitor.domain.analysis.WatchCandidate(
                code = c,
                name = fin?.name?.ifBlank { c } ?: c,
                pullbackPct = pos.pullbackPct,
                limitUpStreak = pos.limitUpStreak,
                earningsConfirmed = earn,
                pureTheme = pureTheme,
                isEtf = isEtf,
                landmineLevel = landmineLevel
            )
            val verdict = ObservationWatchlistEngine.evaluate(candidate)
            _ui.value = _ui.value.copy(watchVerdict = verdict, watchLoading = false,
                message = "观察仓裁定基于 ${pos.bars} 根真实日线 + ${fin?.reportDate ?: "财报缺失"} 财报；" +
                    "纯题材/ETF 属性由你据实勾选，App 不自动判定")
        }
    }

    fun setFeedCategory(c: String) {
        _ui.value = _ui.value.copy(feedCategory = c)
        rebuildMonthly()
    }

    /** 持仓变更后用缓存资讯重算月度事项关联，避免重复联网。 */
    private fun rebuildMonthly() {
        val linked = linkFeedToHoldings(feedRepo.cached(), repo.loadHoldings())
        val relevant = linked.filter { it.linked }
        val cat = _ui.value.feedCategory
        val filtered = if (cat == "全部") relevant else relevant.filter { it.category == cat }
        _ui.value = _ui.value.copy(feed = linked, monthlyEvents = groupByMonth(filtered))
    }

    /** 研判文案（供 UI 展示，条件句）。 */
    fun assess(item: FeedItem): String = assessEvent(item)

    fun consumeMessage() { _ui.value = _ui.value.copy(message = null) }

    // ---------- OCR 截图识别 ----------
    fun recognize(bitmap: Bitmap) {
        _ui.value = _ui.value.copy(ocrRunning = true, ocrRawText = "", candidates = emptyList(), message = null)
        viewModelScope.launch {
            OcrEngine.recognize(bitmap)
                .onSuccess { text ->
                    val parsed = parseHoldingsFromText(text)
                    _ui.value = _ui.value.copy(
                        ocrRunning = false, ocrRawText = text, candidates = parsed,
                        message = if (parsed.isEmpty()) "未从截图识别到持仓代码，请检查图片或手动录入" else "识别到 ${parsed.size} 只候选，请核对后导入"
                    )
                }
                .onFailure {
                    _ui.value = _ui.value.copy(ocrRunning = false, message = "图片识别失败：${it.message ?: "未知错误"}")
                }
        }
    }

    fun updateCandidate(index: Int, patch: Holding) {
        val list = _ui.value.candidates.toMutableList()
        if (index in list.indices) list[index] = patch
        _ui.value = _ui.value.copy(candidates = list)
    }

    fun removeCandidate(index: Int) {
        _ui.value = _ui.value.copy(candidates = _ui.value.candidates.filterIndexed { i, _ -> i != index })
    }

    fun confirmCandidates() {
        val list = repo.addHoldings(_ui.value.candidates.filter { it.code.isNotBlank() })
        _ui.value = _ui.value.copy(holdings = list, candidates = emptyList(), ocrRawText = "",
            message = "已导入 ${list.size} 只持仓，行情将自动刷新")
        refreshQuotes(); refreshTags(); rebuildMonthly(); loadStrategy()
    }

    // ---------- 手动录入 ----------
    fun addManual(h: Holding) {
        val list = repo.addHoldings(listOf(h))
        _ui.value = _ui.value.copy(holdings = list, message = "已添加 ${h.code}")
        refreshQuotes(); refreshTags(); rebuildMonthly(); loadStrategy()
    }

    fun removeHolding(code: String) {
        val list = repo.removeHolding(code)
        val q = _ui.value.quotes.toMutableMap(); q.remove(code)
        _ui.value = _ui.value.copy(holdings = list, quotes = q, message = "已移除 $code")
        refreshTags(); rebuildMonthly(); loadStrategy()
    }

    // ---------- 一手行情 ----------
    fun refreshQuotes() {
        _ui.value = _ui.value.copy(quotesLoading = true)
        viewModelScope.launch {
            val list = repo.loadHoldings()
            val qs = repo.quotes(list).associateBy { it.code }
            // 用行情一手返回的名称回填 OCR 未识别出的空名称并持久化，保证名称稳定显示
            val filled = list.map { h ->
                val n = qs[h.code]?.name.orEmpty()
                if (h.name.isBlank() && n.isNotBlank()) h.copy(name = n) else h
            }
            if (filled != list) repo.saveHoldings(filled)
            _ui.value = _ui.value.copy(holdings = filled, quotes = qs, quotesLoading = false)
        }
    }

    // ---------- 重大变动 ----------
    fun loadNotices() {
        _ui.value = _ui.value.copy(noticesLoading = true)
        viewModelScope.launch {
            val map = mutableMapOf<String, List<CompanyNotice>>()
            repo.loadHoldings().forEach { map[it.code] = repo.notices(it.code) }
            _ui.value = _ui.value.copy(notices = map, noticesLoading = false,
                message = "已拉取法定披露公告（巨潮），仅展示一手原文标题")
        }
    }

    // ---------- 政策/事件影响分析 ----------
    fun setPolicyInput(s: String) { _ui.value = _ui.value.copy(policyInput = s) }

    fun runImpact() {
        val raw = _ui.value.policyInput.trim()
        val holdings = repo.loadHoldings()
        if (holdings.isEmpty()) {
            _ui.value = _ui.value.copy(message = "请先导入持仓个股")
            return
        }
        _ui.value = _ui.value.copy(analysisRunning = true, message = null)
        viewModelScope.launch {
            // 若尚未拉取公告，先按当前持仓拉取一手公告作为关联线索
            val notices = _ui.value.notices.ifEmpty {
                val m = mutableMapOf<String, List<CompanyNotice>>()
                holdings.forEach { m[it.code] = repo.notices(it.code) }
                m
            }
            if (notices != _ui.value.notices) _ui.value = _ui.value.copy(notices = notices)
            // 按「具体持仓股 × 具体事件」关联：事件关键词 + 该股公告 + 产业链标签
            val results = analyzeHoldingsLinked(holdings, raw, notices, _ui.value.holdingTags)
            val linked = results.count { it.linkBasis.isNotBlank() }
            _ui.value = _ui.value.copy(analyses = results, analysisRunning = false,
                message = if (results.isEmpty()) "请先导入持仓" else
                    "已关联 $linked 只持仓与事件/公告，结论为条件句推演，需以一手原文核查")
        }
    }

    // ---------- 产业链关键环节筛选 ----------
    fun setChainLens(l: String) {
        _ui.value = _ui.value.copy(chainLens = l, chainResults = screenChains(l, _ui.value.chainKeyword))
    }
    fun setChainKeyword(k: String) {
        _ui.value = _ui.value.copy(chainKeyword = k, chainResults = screenChains(_ui.value.chainLens, k))
    }
    fun runChainScreen() {
        _ui.value = _ui.value.copy(chainResults = screenChains(_ui.value.chainLens, _ui.value.chainKeyword),
            holdingTags = tagHoldings(repo.loadHoldings()))
    }

    private fun refreshTags() {
        _ui.value = _ui.value.copy(holdingTags = tagHoldings(repo.loadHoldings()))
    }
}

/** 持仓仪表盘汇总（纯计算，便于单测）。市值/盈亏只用已取到的一手行情，缺失项单列不计入。 */
data class PortfolioSummary(
    val marketValue: Double = 0.0,
    val costValue: Double = 0.0,
    val floatPnl: Double = 0.0,
    val pnlPct: Double = 0.0,
    val pricedCount: Int = 0,
    val missingCount: Int = 0
)

fun summarize(holdings: List<Holding>, quotes: Map<String, HoldingQuote>): PortfolioSummary {
    var mv = 0.0; var cv = 0.0; var priced = 0; var missing = 0
    holdings.forEach { h ->
        val q = quotes[h.code]
        if (q != null && q.status == "ok") {
            mv += q.price * h.qty
            cv += h.cost * h.qty
            priced++
        } else missing++
    }
    val pnl = mv - cv
    return PortfolioSummary(mv, cv, pnl, if (cv > 0) pnl / cv * 100.0 else 0.0, priced, missing)
}
