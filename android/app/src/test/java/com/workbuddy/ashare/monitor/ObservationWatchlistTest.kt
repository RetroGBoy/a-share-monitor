package com.workbuddy.ashare.monitor

import com.workbuddy.ashare.monitor.core.model.FinancialMetrics
import com.workbuddy.ashare.monitor.domain.analysis.*
import org.junit.Assert.*
import org.junit.Test

/**
 * 观察仓建仓纪律引擎测试。
 * 规则来自 2026-11-06 荐股分享的真实性核验 + 真实日线回测（20日 7/7全跌）。
 * 核心：硬风险一票否决 / 连板高位禁追 / 题材≤3% / 业绩确认才可成长档。
 */
class ObservationWatchlistTest {

    private fun cand(
        code: String = "600001", name: String = "测试股",
        pullback: Double = 5.0, streak: Int = 0,
        earn: Boolean = false, theme: Boolean = false, etf: Boolean = false,
        landmine: String = "低"
    ) = WatchCandidate(code, name, pullback, streak, earn, theme, etf, landmine)

    @Test
    fun `财报排雷高风险一票否决_不包装为机会`() {
        val v = ObservationWatchlistEngine.evaluate(cand(landmine = "高", earn = true, pullback = 20.0))
        assertEquals(WatchAction.AVOID, v.action)
        assertEquals(WatchTier.NONE, v.tier)
        assertEquals(0.0, v.maxPositionPct, 0.001)
        assertTrue("须明确一票否决", v.reasons.any { it.contains("否决") || it.contains("高风险") })
    }

    @Test
    fun `连板高位禁止追高_只等回踩`() {
        // 5连板 + 回撤仅3%：浙文影业原型，追高20日-34.25%
        val v = ObservationWatchlistEngine.evaluate(cand(theme = true, streak = 5, pullback = 3.0))
        assertEquals(WatchAction.WAIT_PULLBACK, v.action)
        assertTrue("须提示禁止追高", v.reasons.any { it.contains("追") || it.contains("高位") })
    }

    @Test
    fun `题材仓位封顶3pct且5pct快损`() {
        // 题材 + 回踩到位
        val v = ObservationWatchlistEngine.evaluate(cand(theme = true, pullback = 15.0))
        assertEquals(WatchTier.THEME, v.tier)
        assertEquals(3.0, v.maxPositionPct, 0.001)
        assertEquals(5.0, v.stopLossPct, 0.001)
    }

    @Test
    fun `回踩到位题材才允许小仓试探`() {
        val v = ObservationWatchlistEngine.evaluate(cand(theme = true, pullback = 15.0, streak = 0))
        assertEquals(WatchAction.SMALL_PROBE, v.action)
    }

    @Test
    fun `业绩确认方可进成长档_未确认仅观察`() {
        val confirmed = ObservationWatchlistEngine.evaluate(cand(earn = true, pullback = 15.0))
        assertEquals(WatchTier.GROWTH, confirmed.tier)
        assertEquals(5.0, confirmed.maxPositionPct, 0.001)
        assertEquals(WatchAction.SMALL_PROBE, confirmed.action)

        val unconfirmed = ObservationWatchlistEngine.evaluate(cand(earn = false, pullback = 15.0))
        assertEquals(WatchTier.NONE, unconfirmed.tier)
        assertEquals(WatchAction.OBSERVE, unconfirmed.action)
    }

    @Test
    fun `ETF规避个股财务雷_仓位5pct可分批`() {
        val v = ObservationWatchlistEngine.evaluate(cand(etf = true, pullback = 15.0))
        assertEquals(WatchTier.ETF, v.tier)
        assertEquals(5.0, v.maxPositionPct, 0.001)
        assertTrue("须说明规避个股财务暗雷", v.reasons.any { it.contains("财务") || it.contains("ETF") })
    }

    @Test
    fun `ETF近期涨太多同样不追高`() {
        val v = ObservationWatchlistEngine.evaluate(cand(etf = true, pullback = 2.0, streak = 0))
        assertEquals(WatchAction.WAIT_PULLBACK, v.action)
        assertTrue(v.reasons.any { it.contains("不追高") })
    }

    @Test
    fun `业绩成长但位置偏高先等回踩`() {
        val v = ObservationWatchlistEngine.evaluate(cand(earn = true, pullback = 4.0))
        assertEquals(WatchTier.GROWTH, v.tier)
        assertEquals(WatchAction.WAIT_PULLBACK, v.action)
        assertTrue(v.reasons.any { it.contains("回踩") })
    }

    @Test
    fun `纯题材优先级高于业绩确认_仍封顶3pct`() {
        // 既是题材又标业绩确认：按题材从严，防"业绩高增"话术放大题材仓位
        val v = ObservationWatchlistEngine.evaluate(cand(theme = true, earn = true, pullback = 15.0))
        assertEquals(WatchTier.THEME, v.tier)
        assertEquals(3.0, v.maxPositionPct, 0.001)
    }

    @Test
    fun `诚实边界声明不代下单非建议`() {
        val v = ObservationWatchlistEngine.evaluate(cand(earn = true, pullback = 15.0))
        assertTrue("须声明不代下单", v.caveat.contains("不代下单"))
        assertTrue("须声明非建议", v.caveat.contains("非买卖建议") || v.caveat.contains("非投资建议"))
    }

    @Test
    fun `AVOID动作不高位追涨也不试探`() {
        // 即使回撤到位，硬风险仍AVOID（不与追高逻辑冲突）
        val v = ObservationWatchlistEngine.evaluate(cand(landmine = "高", earn = true, pullback = 30.0))
        assertEquals(WatchAction.AVOID, v.action)
    }

    @Test
    fun `名称为空时用代码回填`() {
        val v = ObservationWatchlistEngine.evaluate(cand(code = "000001", name = ""))
        assertEquals("000001", v.name)
    }

    // ---------- 从真实数据构建客观量 ----------

    private fun kline(closes: List<Double>): List<List<Any>> = closes.mapIndexed { i, c ->
        listOf("2026-01-${i + 1}", c, c - 0.5, c + 0.5, c, 1000.0, c * 1000)
    }

    @Test
    fun `位置量_从日线算回撤`() {
        // 高点10，现价8 -> 回撤20%
        val kl = kline(listOf(9.0, 10.0, 8.0))
        val p = ObservationWatchlistEngine.positionFromKline(kl)
        assertEquals(20.0, p.pullbackPct, 0.11)
    }

    @Test
    fun `连板数_从日线算连续涨停`() {
        // 10 -> 11 -> 12.1 两根约10%涨停
        val kl = kline(listOf(10.0, 11.0, 12.1))
        val p = ObservationWatchlistEngine.positionFromKline(kl)
        assertEquals(2, p.limitUpStreak)
    }

    @Test
    fun `连板数为0当无连续涨停`() {
        val kl = kline(listOf(10.0, 10.2, 10.1))
        assertEquals(0, ObservationWatchlistEngine.positionFromKline(kl).limitUpStreak)
    }

    @Test
    fun `业绩确认需营收净利现金流三者齐备为正`() {
        val good = FinancialMetrics(revenueYoyPct = 94.2, netProfitYoyPct = 82.0, operatingCashFlow = 7.1e9)
        assertTrue(ObservationWatchlistEngine.earningsConfirmed(good))
        val ocfNeg = good.copy(operatingCashFlow = -1e8)
        assertFalse("现金流为负不算确认", ObservationWatchlistEngine.earningsConfirmed(ocfNeg))
        val revNeg = good.copy(revenueYoyPct = -5.0)
        assertFalse("营收下滑不算确认", ObservationWatchlistEngine.earningsConfirmed(revNeg))
        val missing = FinancialMetrics(revenueYoyPct = 94.2, netProfitYoyPct = 82.0)
        assertFalse("数据缺失不误判为确认", ObservationWatchlistEngine.earningsConfirmed(missing))
    }

    @Test
    fun `端到端_德业股份原型业绩确认回踩到位可小仓`() {
        // 真实：德业三季报营收+94.2% 净利+82% 经营现金流+71亿；回撤到位
        val m = FinancialMetrics(revenueYoyPct = 94.2, netProfitYoyPct = 82.0, operatingCashFlow = 7.1e9)
        val c = cand(code = "605117", name = "德业股份", pullback = 15.0, earn = ObservationWatchlistEngine.earningsConfirmed(m))
        val v = ObservationWatchlistEngine.evaluate(c)
        assertEquals(WatchTier.GROWTH, v.tier)
        assertEquals(WatchAction.SMALL_PROBE, v.action)
    }
}
