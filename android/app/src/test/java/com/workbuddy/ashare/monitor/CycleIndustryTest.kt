package com.workbuddy.ashare.monitor

import com.workbuddy.ashare.monitor.core.model.StrategyIndicators
import com.workbuddy.ashare.monitor.domain.analysis.*
import org.junit.Assert.*
import org.junit.Test

/** 周期×产业板块×核心标的 + 量能/资金结构 的纯逻辑单测（JVM）。 */
class CycleIndustryTest {

    /* ===== 周期 × 产业板块 ===== */
    @Test fun `cycle boards cover three cycle types`() {
        val types = CYCLE_BOARDS.map { it.cycleType }.toSet()
        assertTrue(types.contains("信用周期"))
        assertTrue(types.contains("经济周期"))
        assertTrue(types.contains("康波周期"))
    }

    @Test fun `boardsByCycle filters correctly`() {
        val all = boardsByCycle("全部")
        val credit = boardsByCycle("信用周期")
        assertTrue(all.size > credit.size)
        assertTrue(credit.isNotEmpty())
        assertTrue(credit.all { it.cycleType == "信用周期" })
    }

    @Test fun `cycle boards have verify source`() {
        assertTrue(CYCLE_BOARDS.all { it.verify.isNotBlank() })
        assertTrue(CYCLE_BOARDS.all { it.logic.isNotBlank() })
    }

    /* ===== 核心标的（关键核心位置 / 核心利润池） ===== */
    @Test fun `core stocks have real six digit codes`() {
        assertTrue(CORE_STOCKS.isNotEmpty())
        assertTrue(CORE_STOCKS.all { it.code.length == 6 && it.code.all { c -> c.isDigit() } })
    }

    @Test fun `core stocks cover key positions`() {
        val pos = CORE_STOCKS.map { it.position }.toSet()
        assertTrue(pos.contains("核心利润池"))
        assertTrue(pos.contains("关键核心位置"))
        assertTrue(pos.contains("卡脖子"))
    }

    @Test fun `screenCoreStocks by position`() {
        val pool = screenCoreStocks("核心利润池")
        assertTrue(pool.isNotEmpty())
        assertTrue(pool.all { it.position == "核心利润池" })
    }

    @Test fun `screenCoreStocks by keyword code`() {
        val r = screenCoreStocks("全部", "300750")
        assertEquals(1, r.size)
        assertEquals("宁德时代", r.first().name)
    }

    /* ===== 量能比（成交量 vs 波动） ===== */
    @Test fun `volume volatility healthy when volume up and low volatility`() {
        // 量比1.5、波动1.5% => vv=1.5/(0.75)=2.0 且量比>=1.2 => 量增价稳健康
        val v = analyzeVolumeVolatility(1.5, 1.5)
        assertTrue(v.vvRatio > 1.5)
        assertTrue(v.label.contains("健康"))
    }

    @Test fun `volume volatility divergence when high volatility`() {
        // 量比1.4、波动3.5% => vv=1.4/1.75=0.8 <0.8? 约0.8 => 放量剧震分歧
        val v = analyzeVolumeVolatility(1.4, 3.5)
        assertTrue(v.label.contains("分歧"))
    }

    @Test fun `volume volatility ratio computation`() {
        // 量比1.0、波动2.0% => vv=1.0/1.0=1.0
        val v = analyzeVolumeVolatility(1.0, 2.0)
        assertEquals(1.0, v.vvRatio, 0.01)
    }

    /* ===== 资金结构与增量缩量 ===== */
    @Test fun `fund sources have trace and verify`() {
        assertTrue(FUND_SOURCES.size >= 5)
        assertTrue(FUND_SOURCES.all { it.trace.isNotBlank() && it.verify.isNotBlank() })
    }

    @Test fun `analyzeVolumeFund increment up when volume up and price up`() {
        val ind = StrategyIndicators(volRatio = 1.5, atrPct = 1.6, r20 = 8.0)
        val a = analyzeVolumeFund(ind)
        assertTrue(a.increment.contains("增量"))
        assertTrue(a.basis.contains("非实时资金流"))
    }

    @Test fun `analyzeVolumeFund shrink when low volume`() {
        val ind = StrategyIndicators(volRatio = 0.7, atrPct = 1.5, r20 = 2.0)
        val a = analyzeVolumeFund(ind)
        assertTrue(a.increment.contains("缩量") || a.increment.contains("存量"))
    }

    @Test fun `analyzeVolumeFund outflow when volume down price down`() {
        val ind = StrategyIndicators(volRatio = 1.5, atrPct = 2.2, r20 = -7.0)
        val a = analyzeVolumeFund(ind)
        assertTrue(a.increment.contains("抛压") || a.increment.contains("流出"))
    }
}
