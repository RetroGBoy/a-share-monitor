package com.workbuddy.ashare.monitor.core.model

/**
 * 财报排雷指标（来自东方财富财报接口真实字段）。
 * 全部可空：任一数据缺失不误判，明确标注数据不足。
 * @param monetaryFunds 货币资金 MONETARYFUNDS
 * @param interestBearingDebt 有息负债（由短期借款+长期借款+一年内到期+应付债券等聚合，接口若缺则用估算）
 * @param totalEquity 归属母公司所有者权益（净资产）TOTAL_EQUITY
 * @param goodwill 商誉 GOODWILL（null=无商誉）
 * @param operatingCashFlow 本期经营活动现金流净额 NETCASH_OPERATE_PK
 * @param prevOperatingCashFlow 上年同期经营活动现金流净额（用于判断"连续两年为负"）
 */
data class FinancialMetrics(
    val code: String = "",
    val name: String = "",
    val reportDate: String = "",
    val monetaryFunds: Double? = null,
    val interestBearingDebt: Double? = null,
    val totalEquity: Double? = null,
    val goodwill: Double? = null,
    val operatingCashFlow: Double? = null,
    val prevOperatingCashFlow: Double? = null,
    val debtRatio: Double? = null,
    // 业绩确认：营收/归母净利同比%（东方财富真实字段，见 FinancialReportApi）
    val revenueYoyPct: Double? = null,       // TOTALOPERATEREVETZ
    val netProfitYoyPct: Double? = null,     // PARENTNETPROFITTZ
    val source: String = "东方财富财报（第三方真实财务数据）"
)

/** 指数行情（上交所一手源）。 */
data class IndexQuote(
    val name: String,
    val value: String,
    val change: String,
    val timestamp: String = ""
)

/** 预警项。 */
data class AlertItem(val level: String, val text: String)

/** 行情与事件快照（对应原 alertSnapshot）。 */
data class MarketSnapshot(
    val asOf: String = "",
    val indices: List<IndexQuote> = emptyList(),
    val events: List<Map<String, Any>> = emptyList(),
    val alerts: List<AlertItem> = emptyList(),
    val source: String = "",
    val expectedCount: Int = 0,   // 应抓取的指数总数
    val missingCount: Int = 0     // 抓取失败/缺失的指数数（显式展示，不静默丢弃）
) {
    /** 数据完整性说明：如"6 项中 4 项缺失"，用于 UI 诚实提示。 */
    val completenessText: String
        get() = if (expectedCount <= 0) source
                else if (missingCount == 0) "$source · $expectedCount/$expectedCount 完整"
                else "$source · 仅 ${expectedCount - missingCount}/$expectedCount 项成功（$missingCount 项缺失）"
}

/** 周期窗口（财经日历规律）。 */
data class SeasonWindow(
    val id: String,
    val title: String,
    val months: String,
    val desc: String
)

/** 策略信号。 */
data class StrategySignal(
    val key: String,
    val name: String,
    val value: String,
    val direction: Int,
    val note: String
)

/** 策略风格偏好。 */
data class StylePref(val growth: Double = 0.0, val value: Double = 0.0, val spread: Double = 0.0)

/** 实时策略指标（对应 computeIndicators 输出）。 */
data class StrategyIndicators(
    val asOf: String = "",
    val index: String = "上证指数",
    val price: Double = 0.0,
    val ma5: Double = 0.0,
    val ma20: Double = 0.0,
    val ma60: Double = 0.0,
    val aboveMA20: Boolean = false,
    val aboveMA60: Boolean = false,
    val maBull: Boolean = false,
    val maBear: Boolean = false,
    val r5: Double = 0.0,
    val r20: Double = 0.0,
    val volRatio: Double = 0.0,
    val pos60: Double = 0.0,
    val atrPct: Double = 0.0,
    val style: StylePref = StylePref(),
    val series: List<Double> = emptyList(),
    val live: Boolean = false
)

/** 仓位建议。 */
data class PositionAdvice(val range: String, val note: String, val colorHex: String)

/** 策略引擎输出（对应 strategyEngine 输出）。 */
data class StrategyResult(
    val score: Int,
    val state: String,
    val stateKey: String,
    val pos: PositionAdvice,
    val style: String,
    val styleNote: String,
    val signals: List<StrategySignal>,
    val actions: List<String>,
    val triggers: List<String>,
    val indicators: StrategyIndicators
)

/** 参与者 / 风险 / 手法适配档案。 */
data class AdaptProfile(
    val participant: String = "retail",
    val risk: String = "moderate",
    val style: String = "trend",
    val rules: Set<String> = emptySet()
)

/** 设备信息。 */
data class DeviceInfo(
    val installId: String = "",
    val deviceId: String = "",
    val model: String = "",
    val brand: String = "",
    val manufacturer: String = "",
    val osVersion: String = "",
    val sdk: Int = 0,
    val abi: String = "",
    val locale: String = "",
    val timezone: String = "",
    val emulator: Boolean = false,
    val appVersion: String = "",
    val appCode: Int = 0,
    val packageName: String = ""
)

/** 网络状态。 */
data class NetworkStatus(
    val connected: Boolean = false,
    val validated: Boolean = false,
    val type: String = "none",
    val metered: Boolean = false,
    val bandwidthKbps: Int = 0,
    val operator: String = ""
)

/** 版本检查结果。 */
data class UpdateInfo(
    val hasApkUpdate: Boolean = false,
    val currentApkCode: Int = 0,
    val serverApkCode: Int = 0,
    val server: String = "",
    val manifest: Map<String, Any> = emptyMap()
)
