package com.workbuddy.ashare.monitor

import com.workbuddy.ashare.monitor.core.model.MarketSnapshot
import org.junit.Assert.*
import org.junit.Test

/** 行情数据缺失显式化（先验证）：不再静默丢弃失败指数。 */
class DataCompletenessTest {

    @Test
    fun `全部成功时标注完整`() {
        val s = MarketSnapshot(source = "上交所行情云", expectedCount = 6, missingCount = 0)
        assertTrue(s.completenessText.contains("6/6"))
        assertTrue(s.completenessText.contains("完整"))
    }

    @Test
    fun `部分缺失时显式展示成功与缺失数`() {
        val s = MarketSnapshot(source = "上交所行情云", expectedCount = 6, missingCount = 4)
        assertTrue(s.completenessText.contains("2/6"))
        assertTrue(s.completenessText.contains("4 项缺失"))
    }

    @Test
    fun `旧缓存无计数字段时回退到source`() {
        val s = MarketSnapshot(source = "上交所行情云", expectedCount = 0, missingCount = 0)
        assertEquals("上交所行情云", s.completenessText)
    }
}
