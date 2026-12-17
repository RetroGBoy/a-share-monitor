package com.workbuddy.ashare.monitor

import com.workbuddy.ashare.monitor.core.model.FeedItem
import com.workbuddy.ashare.monitor.core.model.Holding
import com.workbuddy.ashare.monitor.core.network.DynamicFeedApi
import com.workbuddy.ashare.monitor.domain.analysis.assessEvent
import com.workbuddy.ashare.monitor.domain.analysis.categorySeverity
import com.workbuddy.ashare.monitor.domain.analysis.filterByCategory
import com.workbuddy.ashare.monitor.domain.analysis.groupByMonth
import com.workbuddy.ashare.monitor.domain.analysis.linkFeedToHoldings
import com.workbuddy.ashare.monitor.domain.analysis.riskCategories
import org.junit.Assert.*
import org.junit.Test

/** 动态资讯链路：解析 + 月度研判（纯函数）单测。 */
class DynamicFeedTest {

    private val sinaJson = """
        {"result":{"status":{"code":0,"msg":"succ"},"data":[
          {"title":"央行宣布降准0.5个百分点","url":"https://finance.sina.com.cn/a.shtml","ctime":"1766000000","media_name":"权威发布"},
          {"title":"某公司发布风险提示公告","url":"https://finance.sina.com.cn/b.shtml","ctime":"1766003600","media_name":"公司资讯"},
          {"title":"日韩股市集体高开","url":"https://finance.sina.com.cn/c.shtml","ctime":"1766080000","media_name":"环球市场"}
        ]}}
    """.trimIndent()

    private val cninfoJson = """
        {"announcements":[
          {"secCode":"300750","secName":"宁德时代","announcementTitle":"关于股东<em>减持</em>计划的公告","announcementTime":1766000000000,"adjunctUrl":"2026/final/001.PDF"},
          {"secCode":"600519","secName":"贵州茅台","announcementTitle":"关于限售股份上市流通的提示性公告","announcementTime":1766080000000,"adjunctUrl":"2026/final/002.PDF"}
        ]}
    """.trimIndent()

    @Test
    fun `parseSinaRoll 解析新闻标题时间来源与分类`() {
        val list = DynamicFeedApi.parseSinaRoll(sinaJson)
        assertEquals(3, list.size)
        assertEquals("央行宣布降准0.5个百分点", list[0].title)
        assertEquals("政策", list[0].category)
        assertEquals("风险", list[1].category)
        assertEquals("资讯", list[2].category)
        assertEquals(DynamicFeedApi.SOURCE_NEWS, list[0].source)
        assertTrue(list[0].ts > 0)
        assertEquals("https://finance.sina.com.cn/a.shtml", list[0].url)
    }

    @Test
    fun `parseCninfo 解析一手公告代码名称与链接`() {
        val list = DynamicFeedApi.parseCninfo(cninfoJson, "减持")
        assertEquals(2, list.size)
        assertEquals("300750", list[0].code)
        assertEquals("宁德时代", list[0].name)
        assertTrue(list[0].title.contains("减持"))
        assertFalse(list[0].title.contains("<em>")) // HTML 标签被清理
        assertEquals(DynamicFeedApi.SOURCE_CNINFO, list[0].source)
        assertTrue(list[0].url.startsWith("https://static.cninfo.com.cn/"))
    }

    @Test
    fun `classifyNotice 正确分类重大事项`() {
        assertEquals("减持", DynamicFeedApi.classifyNotice("关于股东减持股份的公告"))
        assertEquals("解禁", DynamicFeedApi.classifyNotice("限售股份上市流通提示性公告"))
        assertEquals("风险", DynamicFeedApi.classifyNotice("关于收到问询函的风险提示"))
        assertEquals("重组", DynamicFeedApi.classifyNotice("重大资产重组报告书"))
        assertEquals("业绩", DynamicFeedApi.classifyNotice("2026年半年度业绩预告"))
    }

    @Test
    fun `fmtTime 与 fmtMonth 格式化时间戳`() {
        assertTrue(DynamicFeedApi.fmtTime(1766000000).matches(Regex("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}")))
        assertTrue(DynamicFeedApi.fmtMonth(1766000000).matches(Regex("\\d{4}-\\d{2}")))
        assertEquals("", DynamicFeedApi.fmtMonth(0))
    }

    @Test
    fun `linkFeedToHoldings 按代码与名称关联持仓`() {
        val holdings = listOf(Holding(code = "300750", name = "宁德时代"))
        val items = listOf(
            FeedItem("公告A", "t", code = "300750", name = "宁德时代", source = "s", ts = 1),
            FeedItem("宁德时代大涨", "t", source = "s", ts = 2), // 名称命中
            FeedItem("无关新闻", "t", code = "000001", source = "s", ts = 3)
        )
        val linked = linkFeedToHoldings(items, holdings)
        assertTrue(linked[0].linked)
        assertTrue(linked[1].linked)
        assertFalse(linked[2].linked)
    }

    @Test
    fun `groupByMonth 按月份聚合并将关联高风险置顶`() {
        val items = listOf(
            FeedItem("普通", "t", source = "s", category = "资讯", ts = 1766000000),
            FeedItem("持仓解禁", "t", source = "s", category = "解禁", ts = 1766000001, linked = true),
            FeedItem("风险提示", "t", source = "s", category = "风险", ts = 1766000002),
            FeedItem("无时间戳", "t", source = "s", ts = 0)
        )
        val months = groupByMonth(items)
        assertEquals(1, months.size) // 无时间戳被剔除，其余同月
        val top = months[0].items.first()
        assertEquals("持仓解禁", top.title) // linked 优先
        assertEquals(3, months[0].items.size)
    }

    @Test
    fun `filterByCategory 与 riskCategories 一致`() {
        assertTrue(riskCategories().contains("全部"))
        assertTrue(riskCategories().contains("减持"))
        val items = listOf(
            FeedItem("a", "t", source = "s", category = "减持"),
            FeedItem("b", "t", source = "s", category = "政策")
        )
        assertEquals(1, filterByCategory(items, "减持").size)
        assertEquals(2, filterByCategory(items, "全部").size)
    }

    @Test
    fun `categorySeverity 风险等级序`() {
        assertTrue(categorySeverity("风险") > categorySeverity("减持"))
        assertTrue(categorySeverity("减持") > categorySeverity("资讯"))
        assertEquals(0, categorySeverity("未知"))
    }

    @Test
    fun `assessEvent 输出确定方向无中性待核查`() {
        val linked = FeedItem("股东减持", "t", source = "s", category = "减持", linked = true)
        val text = assessEvent(linked)
        assertTrue(text.contains("关联持仓"))
        assertTrue(text.contains("方向："))
        assertTrue(text.contains("业务=") && text.contains("未来预期="))
        assertFalse(text.contains("待核查"))
        assertFalse(text.contains("中性"))
        val policy = FeedItem("央行降准利好券商", "t", source = "s", category = "政策")
        val ptext = assessEvent(policy)
        assertTrue(ptext.contains("方向：正面"))
        assertTrue(ptext.contains("市场信息"))
    }
}
