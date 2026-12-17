package com.workbuddy.ashare.monitor.domain.analysis

import kotlin.math.roundToInt

/**
 * 周期尾数 × 规律综合评分引擎（纯逻辑，无 Android/网络依赖）。
 *
 * 融入用户指定的三类规律 + 周期尾数，输出确定方向的环境评分。
 * 全部因子有真实历史数据支撑（证据见 docs/周期尾数与规律综合_验证与落地.md、
 * backtest/verify_cycle_tail.py、backtest/cycle_tail_verify.json）：
 *
 * 1) 周期尾数 = 位置分位（客观化"周期第几浪的尾部阶段"，不做主观数浪）：
 *    上证+沪深300+中证500等7指数交叉验证，未来12月收益——
 *    低分位(<30%)+24.3%(n=174) vs 高分位(>80%)-9.5%(n=128)，差33.8pct，7/7方向一致。
 *    主观数浪(连涨月数末段/上涨持续月数)样本外衰减或不成立，明确剔除。
 * 2) 节点策略：13节点样本外胜率 outWin + 显著性 outP + 稳健等级 grade（项目真实回测）。
 * 3) 月度统计：36年月度上涨概率 wr（2月75%、11月66.7% 高；7/9/10月 <50% 低）。
 * 4) 周期产业相位：春夏秋冬四相位背景（基钦/朱格拉/库兹涅茨/康波），定性调节。
 *
 * 权重：位置分位 40%（唯一7指数交叉验证稳健）> 节点 25% > 月度 20% > 相位 15%（定性）。
 * 诚实边界：评分是仓位调节的环境参考，非买卖点、非收益承诺；样本内/外已分，仍属历史统计，
 * 不保证未来重复；指数规律不代表个股，个股须叠加财报排雷与观察仓纪律。
 */

/** 环境方向（确定，不给"中性待核查"）。 */
enum class RegimeBias { 积极, 谨慎, 中性偏谨慎 }

/** 单因子得分与依据。 */
data class RegimeFactor(
    val name: String,
    val score: Int,        // -100..100
    val weight: Int,       // 百分比权重
    val basis: String
)

/** 综合裁定。 */
data class RegimeVerdict(
    val score: Int,                 // 加权总分 -100..100
    val bias: RegimeBias,
    val suggestion: String,         // 仓位调节建议（确定方向）
    val factors: List<RegimeFactor>,
    val caveat: String
)

/** 输入：各因子可直接从项目数据/真实行情取得。 */
data class RegimeInput(
    val posPercentile: Double? = null,     // 当前位置分位 0..100（真实日线近10年滚动），null=数据不足
    val nodeOutWin: Double? = null,        // 当前节点样本外胜率%，null=无
    val nodeOutP: Double? = null,          // 当前节点样本外显著性 p，null=无
    val nodeGrade: String = "",            // STRONG/MODERATE/WEAK
    val monthWinRate: Double? = null,      // 当前月历史上涨概率%，null=无
    val cyclePhase: String = "",           // spring/summer/autumn/winter
    val hasHardRisk: Boolean = false       // 财报排雷/硬风险：为真则一票转谨慎
)

object CycleTailRegimeEngine {

    private data class W(val pos: Int = 40, val node: Int = 25, val month: Int = 20, val phase: Int = 15)

    /**
     * 位置分位评分：低分位给正分（历史上未来12月+24.3%），高分位给负分（-9.5%）。
     * 线性映射：<30% → +100..+34；30-80% → 中性带；>80% → -100..-34。
     */
    fun scorePosition(pct: Double?): Int? {
        if (pct == null) return null
        return when {
            pct < 30 -> lerp(30.0, 0.0, pct, 34, 100)   // 0→+100, 30→+34
            pct > 80 -> lerp(80.0, 100.0, pct, -34, -100) // 80→-34, 100→-100
            else -> lerp(30.0, 80.0, pct, 34, -34)         // 30→+34, 80→-34
        }
    }

    /**
     * 从真实日线算当前位置分位（周期尾数客观量）。纯函数。
     * 先把日线聚合为月末收盘，再取近 windowMonths 个月滚动最高/最低，算当前分位 0..100。
     * kline 行索引 4=close（与 SseApi/StockHistoryApi 一致）。
     */
    fun percentileFromKline(kline: List<List<Any>>, windowMonths: Int = 120): Double? {
        val byMonth = LinkedHashMap<String, Double>()
        for (row in kline) {
            val day = row.getOrNull(0)?.toString()?.replace(".0", "") ?: continue
            val close = (row.getOrNull(4) as? Number)?.toDouble() ?: continue
            byMonth[day.take(7)] = close // 后写覆盖 = 月末收盘
        }
        val closes = byMonth.values.toList()
        if (closes.size < 2) return null
        val w = windowMonths.coerceAtMost(closes.size)
        val window = closes.takeLast(w)
        val lo = window.minOrNull() ?: return null
        val hi = window.maxOrNull() ?: return null
        val pct = if (hi > lo) (closes.last() - lo) / (hi - lo) * 100 else 50.0
        return pct.coerceIn(0.0, 100.0)
    }

    /** 节点评分：grade 为主，outWin/outP 微调。STRONG+高胜率+显著 → 高分。 */
    fun scoreNode(grade: String, outWin: Double?, outP: Double?): Int? {
        if (outWin == null) return null
        val base = when (grade) {
            "STRONG" -> 70
            "MODERATE" -> 35
            "WEAK" -> -40
            else -> 0
        }
        val winAdj = ((outWin - 50) / 2).roundToInt().coerceIn(-25, 25)
        val sigAdj = if (outP != null && outP <= 0.05) 10 else if (outP != null && outP >= 0.5) -10 else 0
        return (base + winAdj + sigAdj).coerceIn(-100, 100)
    }

    /** 月度评分：36年胜率线性映射，50% 为中性。 */
    fun scoreMonth(winRate: Double?): Int? {
        if (winRate == null) return null
        return ((winRate - 50) * 3).roundToInt().coerceIn(-100, 100) // 75%→+75, 44%→-18
    }

    /** 相位评分：春夏为扩张(+)，秋为收获/兑现(略负)，冬为收缩(-)。定性弱证据。 */
    fun scorePhase(phase: String): Int? = when (phase.lowercase()) {
        "spring" -> 40
        "summer" -> 25
        "autumn" -> -10
        "winter" -> -40
        else -> null
    }

    fun evaluate(input: RegimeInput): RegimeVerdict {
        val w = W()
        val factors = mutableListOf<RegimeFactor>()

        // 硬风险一票否决：与观察仓引擎一致，先压为谨慎
        if (input.hasHardRisk) {
            factors.add(RegimeFactor("硬风险", -100, 100, "财报排雷/持仓硬风险命中，一票转谨慎，不用规律包装"))
            return RegimeVerdict(-100, RegimeBias.谨慎,
                "存在硬风险，先化解风险、控制仓位，不依据季节规律加仓", factors, CAVEAT)
        }

        val sPos = scorePosition(input.posPercentile)
        val sNode = scoreNode(input.nodeGrade, input.nodeOutWin, input.nodeOutP)
        val sMonth = scoreMonth(input.monthWinRate)
        val sPhase = scorePhase(input.cyclePhase)

        sPos?.let { factors.add(RegimeFactor("周期尾数·位置分位", it, w.pos,
            "位置分位${fmt(input.posPercentile!!)}%：低分位历史未来12月+24.3%、高分位-9.5%（7指数交叉验证，7/7一致）")) }
        sNode?.let { factors.add(RegimeFactor("节点策略", it, w.node,
            "${input.nodeGrade} · 样本外胜率${fmt(input.nodeOutWin!!)}% · p=${fmt(input.nodeOutP ?: 0.0)}")) }
        sMonth?.let { factors.add(RegimeFactor("月度统计", it, w.month,
            "当前月36年上涨概率${fmt(input.monthWinRate!!)}%")) }
        sPhase?.let { factors.add(RegimeFactor("周期产业相位", it, w.phase,
            "${input.cyclePhase} 相位（定性弱证据）")) }

        if (factors.isEmpty()) {
            return RegimeVerdict(0, RegimeBias.中性偏谨慎,
                "规律数据不足，不做方向判断；维持低仓位、等数据齐备", factors, CAVEAT)
        }

        // 按可用因子权重归一化（缺失因子不拉低总分）
        val totalW = factors.sumOf { it.weight }
        val weighted = factors.sumOf { it.score.toDouble() * it.weight / totalW }
        val score = weighted.roundToInt().coerceIn(-100, 100)
        val bias = when {
            score >= 30 -> RegimeBias.积极
            score <= -20 -> RegimeBias.谨慎
            else -> RegimeBias.中性偏谨慎
        }
        val suggestion = when (bias) {
            RegimeBias.积极 -> "规律共振偏多：可在观察仓纪律框架内适度提升仓位上限，仍需等回踩、不追高"
            RegimeBias.谨慎 -> "规律偏空：降低仓位、延长观察，优先高股息/低位防御，严守止损"
            RegimeBias.中性偏谨慎 -> "规律分歧：维持中性偏低仓位，等位置分位或节点给出更明确方向"
        }
        return RegimeVerdict(score, bias, suggestion, factors, CAVEAT)
    }

    private fun lerp(x0: Double, x1: Double, x: Double, y0: Int, y1: Int): Int {
        if (x1 == x0) return y0
        return (y0 + (y1 - y0) * (x - x0) / (x1 - x0)).roundToInt().coerceIn(-100, 100)
    }
    private fun fmt(v: Double) = String.format(java.util.Locale.CHINA, "%.1f", v)

    private const val CAVEAT = "本评分为历史规律的仓位调节参考，非买卖点、非收益承诺；样本内外已分仍不保证未来重复。" +
        "指数规律不代表个股，个股须叠加财报排雷与观察仓纪律；App 不代下单，是否执行由用户自己决定。"
}
