package com.workbuddy.ashare.monitor.domain.analysis

/**
 * 技术识假引擎（纯逻辑，无 Android/网络依赖）。
 *
 * 只实现能用真实日线计算的"顶背离"识假，采用权威三条件过滤：
 *  ① 位置：pos60 高位（>75）才警惕，低位背离可能是洗盘；
 *  ② 动能：MACD 顶背离（价格创新高但 DIF 未创新高）；
 *  ③ 量能：缩量（量比<1）；
 *  ④ 均线：20日均线走平或拐头向下。
 * 四项全共振才判"疑似假突破"（保守策略：宁可漏判，不可误伤导致错误减仓）；单次背离不判——
 * 单边主升浪中 MACD 会反复钝化失效。若高位背离但均线仍上行，仅降级为"洗盘观察"。
 *
 * 大单对倒（托单诱多/压单诱空）需 Level-2 逐笔委托数据，本 App 数据源不具备，
 * 诚实标注为"无法自动研判"，仅提供识别要点清单，绝不伪造主力信号。
 *
 * 立场：顶背离是动能衰减提示、减仓参考，非做空依据，附证伪边界。
 */

enum class FakeSignalType { 疑似假突破, 洗盘观察, 趋势延续, 无信号 }

data class FakeSignalVerdict(
    val type: FakeSignalType,
    val advice: String,
    val caveat: String,
    val l2Note: String,
    val hitConditions: List<String>
)

object TechnicalFakeEngine {

    private val L2_NOTE = "大单对倒（频繁挂出又撤单的托单/压单）需 Level-2 逐笔委托数据才能识别，" +
        "本 App 仅有日线行情、不具备 L2 数据源，无法自动研判，仅提供识别要点：盘中观察大买单挂出后快速撤单（诱多）、" +
        "大卖单砸盘后快速撤单（诱空），结合分时成交量判断；切勿据单一盘口异动追涨杀跌。"

    private val CAVEAT = "顶背离仅为上涨动能衰减提示、减仓参考，非做空依据；单边主升浪中 MACD 会反复钝化而继续上涨，" +
        "横盘震荡市信号频繁虚假。须结合价格位置、成交量、均线及大盘环境复核，概率参考非确定性结论。"

    /**
     * 综合研判。
     * @param pos60 60日价格位置(0-100)，来自 Indicators
     * @param macdTopDivergence 是否检出 MACD 顶背离
     * @param volRatio 量比（今日量能/近20日均量）
     * @param maTurningDown 20日均线是否走平或拐头向下
     */
    fun evaluate(
        pos60: Double,
        macdTopDivergence: Boolean,
        volRatio: Double,
        maTurningDown: Boolean
    ): FakeSignalVerdict {
        val hits = mutableListOf<String>()
        val highPos = pos60 > 75.0
        val shrink = volRatio < 1.0
        if (highPos) hits.add("高位(pos60=${pos60.toInt()})")
        if (macdTopDivergence) hits.add("MACD顶背离")
        if (shrink) hits.add("缩量(量比=${String.format("%.2f", volRatio)})")
        if (maTurningDown) hits.add("均线拐头向下")

        // 四项全共振（保守）：高位 + 顶背离 + 缩量 + 均线拐头，缺一即不判假突破
        val type = if (highPos && macdTopDivergence && shrink && maTurningDown) {
            FakeSignalType.疑似假突破
        } else if (macdTopDivergence) {
            FakeSignalType.洗盘观察
        } else {
            FakeSignalType.趋势延续
        }

        val advice = when (type) {
            FakeSignalType.疑似假突破 -> "高位缩量顶背离，警惕冲高回落：不追高、可逢高减仓兑现部分浮盈，跌破关键位坚决执行止损"
            FakeSignalType.洗盘观察 -> "低位或非共振背离，可能是洗盘：不因单一背离恐慌离场，未跌破关键支撑则耐心持仓"
            FakeSignalType.趋势延续 -> "未见顶背离且量能配合，趋势延续观察；仍须设止损、不满仓"
            FakeSignalType.无信号 -> "数据不足"
        }

        return FakeSignalVerdict(type, advice, CAVEAT, L2_NOTE, hits)
    }

    /**
     * 从真实日线检测 MACD 顶背离：价格创近60日新高，但 DIF 未同步创新高（低于前一次价格高点对应的 DIF）。
     * kline 行: [date, open, low, high, close, volume, amount]，收盘价索引4。
     */
    fun detectMacdTopDivergence(kline: List<List<Any>>): Boolean {
        if (kline.size < 60) return false
        fun close(i: Int) = (kline[i].getOrNull(4) as? Number)?.toDouble() ?: 0.0
        val closes = kline.indices.map { close(it) }
        val dif = macdDif(closes)
        val n = closes.size
        // 近60日价格最高点位置
        val recent = (n - 60) until n
        val pricePeakIdx = recent.maxByOrNull { closes[it] } ?: return false
        // 找此前（60日窗口之前）的一个价格高点作为对照
        val older = 0 until (n - 60)
        if (older.isEmpty()) return false
        val olderPeakIdx = older.maxByOrNull { closes[it] } ?: return false
        // 顶背离：价格创新高（近高点 > 前高点），但 DIF 反而更低
        val priceHigher = closes[pricePeakIdx] > closes[olderPeakIdx]
        val difLower = dif[pricePeakIdx] < dif[olderPeakIdx]
        return priceHigher && difLower
    }

    /** 计算 DIF（EMA12 - EMA26）。 */
    private fun macdDif(closes: List<Double>): List<Double> {
        if (closes.isEmpty()) return emptyList()
        var ema12 = closes[0]
        var ema26 = closes[0]
        val k12 = 2.0 / (12 + 1)
        val k26 = 2.0 / (26 + 1)
        return closes.map { c ->
            ema12 = c * k12 + ema12 * (1 - k12)
            ema26 = c * k26 + ema26 * (1 - k26)
            ema12 - ema26
        }
    }
}
