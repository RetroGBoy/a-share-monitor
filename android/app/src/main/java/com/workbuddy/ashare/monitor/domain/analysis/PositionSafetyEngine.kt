package com.workbuddy.ashare.monitor.domain.analysis

import com.workbuddy.ashare.monitor.core.model.Holding

/**
 * 仓位保命引擎（纯逻辑，无 Android 依赖）。
 *
 * 理论依据（详见 docs/散户生存实战体系_理论论证.md）：
 *  - 单票<20%：避免单一黑天鹅致本金永久损失（分散化 + 凯利约束）。
 *  - 止损铁律：预设 -5%/-8% 并机械执行，对抗损失厌恶（不愿认亏→死扛）。
 *  - 单笔亏损≤总资金2%、绝不补仓摊平：补仓摊平=加倍下注于错误判断。
 *
 * 全部输出为确定性算术 + 执行提醒。App 不代下单，止损需用户自己执行（诚实标注）。
 */

data class PositionRiskItem(
    val code: String,
    val name: String,
    val weightPct: Double,            // 市值/总市值
    val overLimit: Boolean,           // 是否超单票上限
    val stopLossPrice: Double,        // 止损价 = cost*(1-pct/100)
    val stopLossTriggered: Boolean,   // 现价是否跌破止损价
    val lossPct: Double               // 当前浮盈亏%
)

data class PositionSafetyVerdict(
    val items: List<PositionRiskItem>,
    val totalValue: Double,
    val top3WeightPct: Double,
    val overLimitCount: Int,
    val stopLossCount: Int,
    val notes: List<String>,
    val caveat: String
)

object PositionSafetyEngine {

    private const val SINGLE_LIMIT_PCT = 20.0

    fun evaluate(
        holdings: List<Holding>,
        prices: Map<String, Double>,
        stopLossPct: Double
    ): PositionSafetyVerdict {
        // 市值 = qty * 现价（缺现价则用成本价兜底，标注）
        val values = holdings.associate { h ->
            val price = prices[h.code] ?: h.cost
            h.code to h.qty * price
        }
        val total = values.values.sum()
        val items = holdings.map { h ->
            val price = prices[h.code] ?: h.cost
            val value = values[h.code] ?: 0.0
            val weight = if (total > 0) value / total * 100 else 0.0
            val stop = h.cost * (1 - stopLossPct / 100.0)
            val loss = if (h.cost > 0) (price / h.cost - 1) * 100 else 0.0
            PositionRiskItem(
                code = h.code, name = h.name.ifBlank { h.code },
                weightPct = round1(weight), overLimit = weight > SINGLE_LIMIT_PCT,
                stopLossPrice = round2(stop), stopLossTriggered = price > 0 && price <= stop,
                lossPct = round1(loss)
            )
        }
        val top3 = items.sortedByDescending { it.weightPct }.take(3).sumOf { it.weightPct }
        val overCount = items.count { it.overLimit }
        val stopCount = items.count { it.stopLossTriggered }

        val notes = mutableListOf<String>()
        if (overCount > 0) notes.add("$overCount 只持仓单票占比超 20%，黑天鹅风险集中，建议分散")
        if (top3 > 60.0) notes.add("前三大持仓占比 ${round1(top3)}%，集中度偏高，注意组合分散")
        if (stopCount > 0) notes.add("$stopCount 只持仓已跌破止损线，机械执行止损、严禁补仓摊平")
        if (items.any { it.lossPct < -10 }) notes.add("有持仓浮亏超 10%，核对原始买入逻辑是否被证伪，勿盲目扛单")
        if (notes.isEmpty()) notes.add("仓位结构未见明显风险，仍须预设止损并控制单票 ≤20%")

        return PositionSafetyVerdict(
            items = items, totalValue = total, top3WeightPct = round1(top3),
            overLimitCount = overCount, stopLossCount = stopCount, notes = notes,
            caveat = "止损线为机械纪律提醒，App 不代下单，是否执行由用户自己决定；" +
                "仓位与止损只能降低本金永久损失概率，不能保证盈利，非投资建议。"
        )
    }

    private fun round1(v: Double) = Math.round(v * 10) / 10.0
    private fun round2(v: Double) = Math.round(v * 100) / 100.0
}
