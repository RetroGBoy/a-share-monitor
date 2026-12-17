package com.workbuddy.ashare.monitor

import com.workbuddy.ashare.monitor.core.network.DynamicFeedApi
import com.workbuddy.ashare.monitor.core.network.ThirdPartyQuoteApi
import org.junit.Assert.*
import org.junit.Test

/**
 * 网络报文解析"集成"测试（真实报文样本，纯函数，无需真机/网络）。
 * 覆盖验收报告缺陷 C：外部接口字段漂移、HTML 噪声、编码后文本、异常不崩溃。
 * 这些是最脆弱、最该被测的环节。
 */
class NetworkParsingIntegrationTest {

    // ---------- 腾讯行情（真实报文结构，~ 分隔，33+ 字段）----------
    private fun tencentRaw(sym: String, name: String, price: String) =
        "v_$sym=\"51~$name~${sym.removePrefix("sz").removePrefix("sh")}~$price~10.00~10.05~10.20~100~0~0~0~0~0~0~0~0~0~0~0~0~0~0~0~0~0~0~0~0~0~0~20261217145630~0.10~1.00~10.30~9.70~0~0~0~\""

    @Test
    fun `腾讯行情真实报文解析正确`() {
        val q = ThirdPartyQuoteApi.parseTencent(tencentRaw("sz000001", "平安银行", "10.10"), "000001")
        assertNotNull(q)
        assertEquals("平安银行", q!!.name)
        assertEquals(10.10, q.price, 0.0001)
        assertEquals(1.00, q.changePct, 0.0001)
        assertTrue(q.source.contains("第三方真实行情"))
    }

    @Test
    fun `腾讯行情代码不匹配时拒绝冒充`() {
        // 请求 000001 却返回 600000 → 必须拒绝，防止指数/个股错配
        assertNull(ThirdPartyQuoteApi.parseTencent(tencentRaw("sh600000", "浦发银行", "9.0"), "000001"))
    }

    @Test
    fun `腾讯行情字段截断或非法价格不崩溃`() {
        assertNull(ThirdPartyQuoteApi.parseTencent("v_x=\"1~a~b\"", "000001"))
        assertNull(ThirdPartyQuoteApi.parseTencent(tencentRaw("sz000001", "平安", "N/A"), "000001"))
        assertNull(ThirdPartyQuoteApi.parseTencent("garbage", "000001"))
    }

    // ---------- 新浪行情（逗号分隔，32 字段）----------
    private fun sinaRaw(): String {
        val f = MutableList(32) { "0" }
        f[0] = "平安银行"; f[2] = "10.00"; f[3] = "10.10"
        f[30] = "2026-12-17"; f[31] = "14:56:30"
        return "var hq_str_sz000001=\"" + f.joinToString(",") + "\";"
    }

    @Test
    fun `新浪行情真实报文解析正确`() {
        val q = ThirdPartyQuoteApi.parseSina(sinaRaw(), "000001")
        assertNotNull(q)
        assertEquals("平安银行", q!!.name)
        assertEquals(10.10, q.price, 0.0001)
        assertEquals(1.0, q.changePct, 0.01) // (10.10-10.00)/10.00
        assertTrue(q.source.contains("新浪"))
    }

    @Test
    fun `新浪行情日期字段漂移时仍不崩溃`() {
        // 只有 4 个字段（字段漂移/降级响应）：价格合法应返回对象，日期字段取空而不抛异常
        val q = ThirdPartyQuoteApi.parseSina("var hq_str_sz000001=\"平安,10,10,10\";", "000001")
        assertNotNull(q)
        assertEquals(10.0, q!!.price, 0.0001)
        // 完全畸形输入应返回 null 而非抛异常
        assertNull(ThirdPartyQuoteApi.parseSina("garbage", "000001"))
    }

    // ---------- 新浪滚动新闻（JSON + HTML 噪声 + 分类）----------
    private val sinaRollJson = """
        {"result":{"data":[
          {"title":"央行宣布<em>降准</em>0.5个百分点","ctime":"1765950000","media_name":"证券时报","url":"http://a","chunk":[]},
          {"title":"&nbsp;某公司因违规被证监会立案调查","ctime":"1765940000","media_name":"新浪财经","url":"http://b"},
          {"title":"","ctime":"0","media_name":"x"}
        ]}}
    """.trimIndent()

    @Test
    fun `新浪滚动新闻解析清洗HTML并分类`() {
        val items = DynamicFeedApi.parseSinaRoll(sinaRollJson)
        assertEquals(2, items.size) // 空标题被过滤
        assertEquals("央行宣布降准0.5个百分点", items[0].title) // <em> 被清洗
        assertEquals("政策", items[0].category)
        assertTrue(items[1].title.startsWith("某公司")) // &nbsp; 被清洗
        assertEquals("风险", items[1].category)
        assertTrue(items[0].source.contains("新浪财经滚动"))
    }

    @Test
    fun `新闻分类覆盖政策风险资讯三类`() {
        assertEquals("政策", DynamicFeedApi.classifyNews("国常会部署稳增长政策"))
        assertEquals("风险", DynamicFeedApi.classifyNews("公司遭立案调查并处罚"))
        assertEquals("资讯", DynamicFeedApi.classifyNews("某公司发布新产品"))
    }

    // ---------- 巨潮公告（一手，关键词分类、URL 拼接）----------
    private val cninfoJson = """
        {"announcements":[
          {"secCode":"000001","secName":"平安银行","announcementTitle":"关于股东<em>减持</em>计划的公告","announcementTime":1765950000000,"adjunctUrl":"finalpage/2026/000001.pdf"},
          {"secCode":"600000","secName":"浦发银行","announcementTitle":"","announcementTime":0,"adjunctUrl":""}
        ]}
    """.trimIndent()

    @Test
    fun `巨潮公告解析保留一手原文并拼URL分类`() {
        val items = DynamicFeedApi.parseCninfo(cninfoJson, "减持")
        assertEquals(1, items.size) // 空标题过滤
        assertEquals("关于股东减持计划的公告", items[0].title)
        assertEquals("000001", items[0].code)
        assertEquals("减持", items[0].category)
        assertEquals("https://static.cninfo.com.cn/finalpage/2026/000001.pdf", items[0].url)
    }

    @Test
    fun `畸形JSON返回空列表不崩溃`() {
        assertTrue(DynamicFeedApi.parseSinaRoll("not json").isEmpty())
        assertTrue(DynamicFeedApi.parseSinaRoll("{}").isEmpty())
        assertTrue(DynamicFeedApi.parseCninfo("not json", "减持").isEmpty())
    }
}
