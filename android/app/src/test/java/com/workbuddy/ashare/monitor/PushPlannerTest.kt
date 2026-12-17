package com.workbuddy.ashare.monitor

import com.workbuddy.ashare.monitor.core.model.FeedItem
import com.workbuddy.ashare.monitor.domain.analysis.ContrarianType
import com.workbuddy.ashare.monitor.domain.analysis.ImportanceLevel
import com.workbuddy.ashare.monitor.domain.analysis.PushDecision
import com.workbuddy.ashare.monitor.domain.analysis.PushPlanner
import org.junit.Assert.*
import org.junit.Test

/**
 * 推送编排测试（先验证）：仅 P0/P1 推送、按重要性排序、上限截断、去重、反常识信号改写文案。
 */
class PushPlannerTest {

    private fun item(t: String, linked: Boolean = true, cat: String = "风险") =
        FeedItem(title = t, time = "", source = "巨潮资讯法定披露", category = cat, linked = linked)

    @Test
    fun `仅P0P1进入推送且按重要性降序`() {
        val items = listOf(
            item("央行宣布降准", linked = false, cat = "政策"), // P2 不推
            item("公司业绩预增", cat = "业绩"),                 // P1
            item("股东减持并退市风险", cat = "风险")           // P0
        )
        val pushed = PushPlanner.plan(items, alreadyPushed = emptySet(), contrarianEnabled = false, maxPerRefresh = 5)
        assertTrue(pushed.isNotEmpty())
        pushed.forEach { assertTrue("只能推P0/P1：${it.title}", it.level == ImportanceLevel.P0 || it.level == ImportanceLevel.P1) }
        assertEquals(ImportanceLevel.P0, pushed.first().level)
    }

    @Test
    fun `已推送过的不重复推送`() {
        val it = item("股东减持", cat = "风险")
        val key = PushPlanner.keyOf(it)
        val pushed = PushPlanner.plan(listOf(it), alreadyPushed = setOf(key), contrarianEnabled = false, maxPerRefresh = 5)
        assertTrue("已推送的不再推", pushed.isEmpty())
    }

    @Test
    fun `每次刷新推送数量有上限防打扰`() {
        val items = (1..8).map { item("公司股东减持第${it}号公告", cat = "风险") }
        val pushed = PushPlanner.plan(items, emptySet(), false, maxPerRefresh = 3)
        assertEquals("上限3条", 3, pushed.size)
    }

    @Test
    fun `反常识信号改写推送文案并附理论边界`() {
        val it = item("业绩大幅增长超预期并中标大单此前已普遍预计连日涨停天量成交", cat = "业绩")
        val pushed = PushPlanner.plan(listOf(it), emptySet(), contrarianEnabled = true, maxPerRefresh = 5)
        assertEquals(1, pushed.size)
        val d: PushDecision = pushed.first()
        assertNotNull("应附带反常识信号", d.contrarian)
        assertTrue("文案应含兑现风险提示", d.notificationText.contains("兑现") || d.notificationText.contains("警惕"))
        assertTrue("必须含非确定性边界", d.notificationText.contains("参考") || d.notificationText.contains("概率") || d.notificationText.contains("非确定"))
    }

    @Test
    fun `关闭反常识时仅按重要性推送不改写`() {
        val it = item("业绩大幅增长超预期并中标大单此前已普遍预计连日涨停天量成交", cat = "业绩")
        val off = PushPlanner.plan(listOf(it), emptySet(), false, 5).first()
        assertNull("关闭时不计算反常识", off.contrarian)
    }

    @Test
    fun `推送键稳定可用于去重`() {
        val a = item("股东减持", cat = "风险")
        val b = item("股东减持", cat = "风险")
        assertEquals(PushPlanner.keyOf(a), PushPlanner.keyOf(b))
    }
}
