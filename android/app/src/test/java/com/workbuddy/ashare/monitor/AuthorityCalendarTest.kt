package com.workbuddy.ashare.monitor

import com.workbuddy.ashare.monitor.core.ocr.extractCodes
import com.workbuddy.ashare.monitor.core.ocr.isAShareCode
import com.workbuddy.ashare.monitor.core.ocr.isFundCode
import com.workbuddy.ashare.monitor.core.ocr.parseHoldingsFromText
import com.workbuddy.ashare.monitor.domain.analysis.*
import org.junit.Assert.*
import org.junit.Test

/** 权威节点日历 + 基金识别 单测。 */
class AuthorityCalendarTest {

    @Test fun `nthWeekday computes third friday`() {
        // 2026年12月第三个周五 = 12/18
        assertEquals(18, nthWeekday(2026, 12, java.util.Calendar.FRIDAY, 3))
        // 2026年12月第四个周三 = 12/23
        assertEquals(23, nthWeekday(2026, 12, java.util.Calendar.WEDNESDAY, 4))
    }

    @Test fun `authority calendar covers all categories`() {
        val nodes = buildAuthorityCalendar(2026)
        assertTrue(nodes.size >= 30)
        val cats = nodes.map { it.category }.toSet()
        assertTrue(cats.containsAll(NodeCategory.values().toList()))
        // 每个节点必须有来源与决策参考
        assertTrue(nodes.all { it.authority.isNotBlank() && it.decision.isNotBlank() })
    }

    @Test fun `authority calendar has exchange nodes 12 months`() {
        val nodes = buildAuthorityCalendar(2026)
        val fut = nodes.filter { it.id.startsWith("ex_fut_") }
        assertEquals(12, fut.size)
        assertTrue(fut.all { it.authority.contains("金融期货") })
    }

    @Test fun `authority calendar nodes have conditional direction`() {
        val nodes = buildAuthorityCalendar(2026)
        assertTrue(nodes.all { it.direction.contains("条件句") })
    }

    @Test fun `upcoming nodes returns limited list`() {
        val nodes = buildAuthorityCalendar(2026)
        val up = upcomingNodes(nodes, 12, 6)
        assertTrue(up.isNotEmpty())
        assertTrue(up.size <= 6)
    }

    @Test fun `fund codes recognized`() {
        assertTrue(isFundCode("510300"))  // 沪ETF
        assertTrue(isFundCode("159915"))  // 深ETF
        assertTrue(isFundCode("161725"))  // 深LOF
        assertFalse(isFundCode("600519")) // 股票
        assertTrue(isAShareCode("510300")) // 基金也是合法证券代码
    }

    @Test fun `extractCodes includes funds`() {
        val codes = extractCodes("510300 300ETF 159915 创业板ETF 600519 贵州茅台")
        assertTrue(codes.contains("510300"))
        assertTrue(codes.contains("159915"))
        assertTrue(codes.contains("600519"))
    }

    @Test fun `parse holding fund with qty cost`() {
        val h = parseHoldingsFromText("300ETF 510300 数量 1000 成本 3.90")
        val etf = h.first { it.code == "510300" }
        assertEquals(1000.0, etf.qty, 0.01)
        assertEquals(3.90, etf.cost, 0.01)
    }
}
