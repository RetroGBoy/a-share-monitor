package com.workbuddy.ashare.monitor

import com.workbuddy.ashare.monitor.core.model.FeedItem
import com.workbuddy.ashare.monitor.domain.analysis.ImportanceEngine
import com.workbuddy.ashare.monitor.domain.analysis.ImportanceLevel
import com.workbuddy.ashare.monitor.domain.analysis.decideText
import org.junit.Assert.*
import org.junit.Test

/**
 * 内容重要性分级引擎测试（先验证）。
 * 要求：按"持仓关联×信源×事件类型×方向强度×硬风险"分级；仅 P0/P1 触发推送；硬风险优先。
 */
class ImportanceEngineTest {

    private fun item(title: String, source: String, category: String, linked: Boolean) =
        FeedItem(title = title, time = "", source = source, category = category, linked = linked)

    @Test
    fun `持仓相关硬风险事件判为P0且必须推送`() {
        val it = item("某公司股东拟清仓式减持并触及退市风险警示", "巨潮资讯法定披露", "风险", true)
        val v = ImportanceEngine.grade(it)
        assertEquals(ImportanceLevel.P0, v.level)
        assertTrue("P0 必须推送", v.shouldNotify)
        assertTrue("应说明硬风险优先", v.reasons.any { it.contains("硬风险") || it.contains("减持") || it.contains("退市") })
    }

    @Test
    fun `非持仓的一手重大政策降为P2不推送`() {
        val it = item("央行宣布降准0点5个百分点", "央行官网一手披露", "政策", false)
        val v = ImportanceEngine.grade(it)
        assertEquals(ImportanceLevel.P2, v.level)
        assertFalse("非持仓 P2 不推送", v.shouldNotify)
    }

    @Test
    fun `持仓相关一手公告为P1且推送`() {
        val it = item("公司发布业绩预增公告净利润大幅增长", "巨潮资讯法定披露", "业绩", true)
        val v = ImportanceEngine.grade(it)
        assertEquals(ImportanceLevel.P1, v.level)
        assertTrue("P1 推送", v.shouldNotify)
    }

    @Test
    fun `持仓相关但一般资讯弱信号为P2不推送`() {
        val it = item("市场传闻某公司有新订单", "新浪财经滚动", "资讯", true)
        val v = ImportanceEngine.grade(it)
        assertEquals(ImportanceLevel.P2, v.level)
        assertFalse("弱证据 P2 不推送", v.shouldNotify)
    }

    @Test
    fun `非持仓一般资讯为P3最低不推送`() {
        val it = item("某行业召开年度会议", "新浪财经滚动", "资讯", false)
        val v = ImportanceEngine.grade(it)
        assertEquals(ImportanceLevel.P3, v.level)
        assertFalse("P3 不推送", v.shouldNotify)
    }

    @Test
    fun `硬性风险优先于反常识机会不降级`() {
        // 即便字面是利好措辞，只要触及解禁/减持等硬风险，也不得因"利空出尽"逻辑降级为不推送
        val it = item("业绩超预期但大股东宣布大额减持解禁", "巨潮资讯法定披露", "风险", true)
        val v = ImportanceEngine.grade(it)
        assertTrue("硬风险必须至少 P0/P1", v.level == ImportanceLevel.P0 || v.level == ImportanceLevel.P1)
        assertTrue("硬风险必须触发推送", v.shouldNotify)
        assertTrue("硬风险优先标记", v.reasons.any { it.contains("优先") || it.contains("硬风险") })
    }

    @Test
    fun `分级结果稳定可解释且带分数`() {
        val it = item("公司业绩预增并获大单", "巨潮资讯法定披露", "业绩", true)
        val v = ImportanceEngine.grade(it)
        assertTrue(v.score > 0)
        assertTrue(v.reasons.isNotEmpty())
        assertTrue(v.summary.isNotBlank())
    }
}
