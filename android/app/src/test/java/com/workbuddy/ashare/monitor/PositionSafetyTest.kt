package com.workbuddy.ashare.monitor

import com.workbuddy.ashare.monitor.core.model.Holding
import com.workbuddy.ashare.monitor.domain.analysis.PositionSafetyEngine
import com.workbuddy.ashare.monitor.domain.analysis.PositionRiskItem
import org.junit.Assert.*
import org.junit.Test

/**
 * 仓位保命引擎测试（先验证）。
 * 单票<20% + 止损线(-8%)触发 + 集中度 + 补仓摊平纪律。
 * 输入持仓 qty/cost + 现价，输出确定性算术 + 执行提醒（App 不代下单）。
 */
class PositionSafetyTest {

    private fun holding(code: String, qty: Double, cost: Double) =
        Holding(code = code, name = code, qty = qty, cost = cost)

    @Test
    fun `单票占比超20触发超限`() {
        // 总市值10万，A占7万=70%
        val hs = listOf(holding("600001", 70000.0 / 10, 10.0), holding("600002", 30000.0 / 10, 10.0))
        val prices = mapOf("600001" to 10.0, "600002" to 10.0)
        val v = PositionSafetyEngine.evaluate(hs, prices, stopLossPct = 8.0)
        val a = v.items.first { it.code == "600001" }
        assertTrue("A占比70%应超限", a.weightPct > 20.0)
        assertTrue("应标记超限", a.overLimit)
    }

    @Test
    fun `止损线正确计算`() {
        // cost=10, 止损8% -> 9.2
        val hs = listOf(holding("600001", 1000.0, 10.0))
        val v = PositionSafetyEngine.evaluate(hs, mapOf("600001" to 9.5), stopLossPct = 8.0)
        val item = v.items.first()
        assertEquals(9.2, item.stopLossPrice, 0.001)
        assertFalse("9.5 未跌破 9.2 不触发", item.stopLossTriggered)
    }

    @Test
    fun `跌破止损线触发警示`() {
        val hs = listOf(holding("600001", 1000.0, 10.0))
        val v = PositionSafetyEngine.evaluate(hs, mapOf("600001" to 9.0), stopLossPct = 8.0)
        assertTrue("9.0 跌破 9.2 应触发", v.items.first().stopLossTriggered)
        assertTrue("应含止损执行提醒", v.notes.any { it.contains("止损") || it.contains("执行") })
    }

    @Test
    fun `集中度过高给出提示`() {
        val hs = listOf(
            holding("600001", 1000.0, 10.0), holding("600002", 1000.0, 10.0),
            holding("600003", 1000.0, 10.0), holding("600004", 50.0, 10.0)
        )
        val prices = mapOf("600001" to 10.0, "600002" to 10.0, "600003" to 10.0, "600004" to 10.0)
        val v = PositionSafetyEngine.evaluate(hs, prices, stopLossPct = 8.0)
        assertTrue("前3大占比应很高", v.top3WeightPct > 90.0)
        assertTrue("应提示分散", v.notes.any { it.contains("分散") || it.contains("集中") })
    }

    @Test
    fun `App不代下单诚实标注`() {
        val hs = listOf(holding("600001", 1000.0, 10.0))
        val v = PositionSafetyEngine.evaluate(hs, mapOf("600001" to 9.0), stopLossPct = 8.0)
        assertTrue("须声明止损需用户自己执行", v.caveat.contains("自己") || v.caveat.contains("自行") || v.caveat.contains("不代"))
    }

    @Test
    fun `无持仓时返回空`() {
        val v = PositionSafetyEngine.evaluate(emptyList(), emptyMap(), 8.0)
        assertTrue(v.items.isEmpty())
    }
}
