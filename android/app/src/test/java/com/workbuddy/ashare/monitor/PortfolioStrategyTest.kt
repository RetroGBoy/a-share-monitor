package com.workbuddy.ashare.monitor

import com.workbuddy.ashare.monitor.core.model.PositionAdvice
import com.workbuddy.ashare.monitor.core.model.StrategyResult
import com.workbuddy.ashare.monitor.domain.strategy.aggregatePortfolioStrategies
import org.junit.Assert.*
import org.junit.Test

/**
 * 持仓组合策略聚合（先验证）。
 * 目标：仓位建议应基于用户实际持仓个股，而非只看大盘。
 * 风控原则：组合仓位取个股中最保守档（木桶效应），大盘状态作为背景参考。
 */
class PortfolioStrategyTest {

    private fun result(code: String, stateKey: String, score: Int) = StrategyResult(
        score = score, state = stateKey, stateKey = stateKey,
        pos = PositionAdvice("5–7成", "", "#F0453A"),
        style = "", styleNote = "", signals = emptyList(),
        actions = emptyList(), triggers = emptyList(),
        indicators = com.workbuddy.ashare.monitor.core.model.StrategyIndicators(index = code)
    )

    @Test
    fun `空持仓时组合策略为空态`() {
        val agg = aggregatePortfolioStrategies(emptyList(), result("000001", "range", 0))
        assertTrue(agg.perStock.isEmpty())
        assertEquals("range", agg.market.stateKey)
        assertFalse(agg.note.isBlank())
    }

    @Test
    fun `组合仓位取个股最保守档体现木桶效应`() {
        val stocks = listOf(
            result("600000", "attack", 6),
            result("000001", "lean", 3),
            result("300750", "defend", -2)
        )
        val agg = aggregatePortfolioStrategies(stocks, result("000001", "lean", 2))
        assertEquals(3, agg.perStock.size)
        // 含 defend → 组合应降到防守档（0-2成）
        assertEquals("防守观望", agg.combinedState)
        assertTrue(agg.positionRange.contains("1–3成") || agg.positionRange.contains("0–2成"))
    }

    @Test
    fun `全部进攻时组合维持进攻档`() {
        val stocks = listOf(result("600000", "attack", 6), result("000001", "attack", 5))
        val agg = aggregatePortfolioStrategies(stocks, result("000001", "attack", 6))
        assertEquals("趋势进攻", agg.combinedState)
    }

    @Test
    fun `分级分布统计正确`() {
        val stocks = listOf(
            result("a", "attack", 5), result("b", "attack", 4),
            result("c", "defend", -2), result("d", "range", 0)
        )
        val agg = aggregatePortfolioStrategies(stocks, result("000001", "range", 0))
        assertEquals(2, agg.stateCounts["attack"])
        assertEquals(1, agg.stateCounts["defend"])
        assertEquals(1, agg.stateCounts["range"])
    }
}
