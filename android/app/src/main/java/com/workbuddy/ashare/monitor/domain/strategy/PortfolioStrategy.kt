package com.workbuddy.ashare.monitor.domain.strategy

import com.workbuddy.ashare.monitor.core.model.StrategyResult

/**
 * 持仓组合策略聚合（纯领域逻辑，无 Android/网络依赖）。
 * 把"只看大盘"的策略升级为"基于用户实际持仓个股逐票评估 + 组合聚合"。
 */
data class PortfolioStrategyResult(
    val perStock: List<StrategyResult>,   // 每只持仓个股的策略结果（code 在 indicators.index）
    val market: StrategyResult,           // 大盘/市场环境（背景参考）
    val combinedState: String,            // 组合综合状态（中文）
    val stateKey: String,                 // 组合综合状态 key
    val positionRange: String,            // 组合仓位建议（木桶效应取最保守）
    val stateCounts: Map<String, Int>,    // 各状态个股数量分布
    val note: String                      // 说明
)

/** 状态严重度：数值越大越保守。组合取最保守档（木桶效应）。 */
private val SEVERITY = listOf("attack", "lean", "range", "left", "defend", "avoid")
private val STATE_CN = mapOf(
    "attack" to "趋势进攻", "lean" to "偏多蓄势", "range" to "震荡整理",
    "left" to "超跌左侧", "defend" to "防守观望", "avoid" to "避险为主"
)
private val STATE_POS = mapOf(
    "attack" to "7–9成", "lean" to "5–7成", "range" to "3–5成",
    "left" to "0–2成观察", "defend" to "1–3成", "avoid" to "0–2成"
)

/**
 * 组合聚合：逐票评估后，按木桶效应取最保守状态作为组合仓位基调；
 * 大盘状态作为背景，仅在无持仓时作为组合状态。
 */
fun aggregatePortfolioStrategies(
    stocks: List<StrategyResult>,
    market: StrategyResult
): PortfolioStrategyResult {
    if (stocks.isEmpty()) {
        return PortfolioStrategyResult(
            perStock = emptyList(), market = market,
            combinedState = STATE_CN[market.stateKey] ?: market.state,
            stateKey = market.stateKey,
            positionRange = STATE_POS[market.stateKey] ?: "3–5成",
            stateCounts = emptyMap(),
            note = "暂无持仓，仅以大盘状态为参考；添加持仓后将逐票评估并聚合"
        )
    }
    val counts = stocks.groupingBy { it.stateKey }.eachCount()
    val worstKey = stocks
        .map { it.stateKey }
        .maxByOrNull { SEVERITY.indexOf(it).coerceAtLeast(0) } ?: "range"
    return PortfolioStrategyResult(
        perStock = stocks, market = market,
        combinedState = STATE_CN[worstKey] ?: worstKey,
        stateKey = worstKey,
        positionRange = STATE_POS[worstKey] ?: "3–5成",
        stateCounts = counts,
        note = "已对 ${stocks.size} 只持仓逐票评估；组合仓位取最保守档「${STATE_CN[worstKey] ?: worstKey}」" +
            "（木桶效应），大盘「${market.state}」为背景参考"
    )
}
