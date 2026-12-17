package com.workbuddy.ashare.monitor

import com.workbuddy.ashare.monitor.domain.analysis.TradingDiscipline
import org.junit.Assert.*
import org.junit.Test

/**
 * 交易纪律清单测试（先验证）。
 * App 无交易流水，无法统计真实交易频率，故做成诚实的行为纪律自查清单。
 */
class TradingDisciplineTest {

    @Test
    fun `五项纪律齐全`() {
        val list = TradingDiscipline.checklist()
        assertTrue("应含单票仓位纪律", list.any { it.title.contains("仓位") || it.title.contains("单票") })
        assertTrue("应含止损纪律", list.any { it.title.contains("止损") })
        assertTrue("应含拒绝频繁交易", list.any { it.title.contains("频繁") || it.title.contains("交易频率") })
        assertTrue("应含耐心持仓", list.any { it.title.contains("耐心") || it.title.contains("寂寞") || it.title.contains("洗盘") })
        assertTrue("应含补仓摊平禁令", list.any { it.title.contains("补仓") || it.title.contains("摊平") })
    }

    @Test
    fun `每条纪律含理论依据`() {
        for (item in TradingDiscipline.checklist()) {
            assertTrue("${item.title} 应含理论依据", item.basis.isNotBlank())
        }
    }

    @Test
    fun `诚实声明无交易流水`() {
        assertTrue("须声明这是自查清单非自动研判", TradingDiscipline.disclaimer.contains("自查") || TradingDiscipline.disclaimer.contains("纪律"))
        assertTrue("须声明App无交易流水", TradingDiscipline.disclaimer.contains("流水") || TradingDiscipline.disclaimer.contains("记录"))
    }
}
