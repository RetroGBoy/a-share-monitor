package com.workbuddy.ashare.monitor

import com.workbuddy.ashare.monitor.core.model.CompanyNotice
import com.workbuddy.ashare.monitor.core.model.Holding
import com.workbuddy.ashare.monitor.core.util.TradingTime
import com.workbuddy.ashare.monitor.domain.analysis.analyzeHoldingsLinked
import com.workbuddy.ashare.monitor.domain.analysis.matchRules
import org.junit.Assert.*
import org.junit.Test

/** 本轮改动纯逻辑单测：事件关联持仓 / 新规则 / 交易时段与隔日 asOf。 */
class RoundSixTest {

    /* ===== 新政策/事件规则 ===== */
    @Test fun `matchRules detects shareholder reduction`() {
        val r = matchRules("股东拟清仓式减持")
        assertTrue(r.any { it.key == "shareholder_reduce" })
    }

    @Test fun `matchRules detects rate hike`() {
        val r = matchRules("央行加息 流动性收紧")
        assertTrue(r.any { it.key == "rate_hike" })
    }

    @Test fun `matchRules detects industry news`() {
        val r = matchRules("光模块厂商中标大单 行业景气上行")
        assertTrue(r.any { it.key == "industry_news" })
    }

    /* ===== 持仓 × 事件关联 ===== */
    @Test fun `linked analysis connects reduce notice to specific holding`() {
        val h = Holding("600519", "贵州茅台", 100.0, 1500.0)
        val notices = mapOf("600519" to listOf(CompanyNotice("600519", "股东减持计划公告", "2026-12-01")))
        val res = analyzeHoldingsLinked(listOf(h), "", notices, emptyMap())
        assertTrue(res.isNotEmpty())
        val reduce = res.first { it.policyName.contains("减持") }
        assertTrue(reduce.linkBasis.contains("减持"))       // 关联依据写明一手公告
        assertTrue(reduce.holdingCode == "600519")
        assertTrue(reduce.direction.contains("减持"))       // 叠加减持方向提示
    }

    @Test fun `linked analysis uses chain tag when event topic empty`() {
        val h = Holding("300750", "宁德时代", 200.0, 180.0)
        val tags = mapOf("300750" to listOf("新能源车·动力电池[利润池]"))
        val res = analyzeHoldingsLinked(listOf(h), "行业景气", emptyMap(), tags)
        assertTrue(res.isNotEmpty())
        assertTrue(res.all { it.linkBasis.isNotBlank() })
    }

    @Test fun `linked analysis covers every holding`() {
        val hs = listOf(Holding("600519", "贵州茅台"), Holding("000001", "平安银行"))
        val res = analyzeHoldingsLinked(hs, "降息", emptyMap(), emptyMap())
        assertEquals(2, res.size)                          // 每只持仓各出一条
        assertTrue(res.any { it.holdingCode == "600519" })
        assertTrue(res.any { it.holdingCode == "000001" })
    }

    /* ===== 交易时段 / 隔日 asOf ===== */
    @Test fun `isTradingNow false on weekend`() {
        // 2026-12-19 是周六 10:00 北京时间（非交易日）
        val sat10 = 1797645600000L
        assertFalse(TradingTime.isTradingNow(sat10))
    }

    @Test fun `asOf marks close for non-trading`() {
        val s = TradingTime.asOf("20261216", "162901", trading = false)
        assertEquals("2026-12-16 收盘", s)
    }

    @Test fun `asOf shows minute for trading`() {
        val s = TradingTime.asOf("20261216", "143012", trading = true)
        assertEquals("2026-12-16 14:30", s)
    }

    @Test fun `asOfClose formats dayk date`() {
        assertEquals("2026-12-16 收盘", TradingTime.asOfClose("20261216"))
    }
}
