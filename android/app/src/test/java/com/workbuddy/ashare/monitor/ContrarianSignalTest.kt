package com.workbuddy.ashare.monitor

import com.workbuddy.ashare.monitor.core.model.FeedItem
import com.workbuddy.ashare.monitor.domain.analysis.ContrarianSignalEngine
import com.workbuddy.ashare.monitor.domain.analysis.ContrarianType
import com.workbuddy.ashare.monitor.domain.analysis.decideText
import org.junit.Assert.*
import org.junit.Test

/**
 * 反常识信号引擎测试（先验证）。
 * 理论：Berkman et al.(2009) Sell on the News / Miller 假说 / PEAD 预期差 / 过度反应反转。
 * 纪律：必须 C1(字面强)+C2(已充分预期)+C3(正式落地)+C4(情绪单边/放量)同时满足才触发；
 *       利空出尽证据门槛高于利好兑现；附证伪边界；绝不承诺确定性。
 */
class ContrarianSignalTest {

    private fun verdict(title: String, source: String = "巨潮资讯法定披露", category: String = "业绩") =
        decideText(title, source, category)

    @Test
    fun `利好落地且已充分预期并放量触发利好兑现风险`() {
        val title = "公司正式披露年报业绩大幅增长超预期并中标大单此前市场已普遍预计连日涨停天量成交"
        val v = ContrarianSignalEngine.evaluate(
            item = FeedItem(title = title, time = "", source = "巨潮资讯法定披露", category = "业绩"),
            decision = verdict(title),
            priorRumored = true,     // C2: 传闻已久
            officialDisclosure = true, // C3: 正式落地
            volumeSpike = true       // C4: 放量
        )
        assertTrue("应触发反常识信号", v.triggered)
        assertEquals(ContrarianType.利好兑现风险, v.type)
        assertTrue("方向应为偏负面警惕", v.impliedDirection.contains("警惕") || v.impliedDirection.contains("减"))
        assertTrue("应附理论依据", v.theoryBasis.contains("Sell on the News") || v.theoryBasis.contains("预期"))
        assertTrue("必须含证伪边界", v.caveat.contains("非确定") || v.caveat.contains("概率") || v.caveat.contains("不必然"))
    }

    @Test
    fun `强利好但未被预期不触发反转以免误伤真超预期`() {
        val title = "公司突发获得重大突破性订单"
        val v = ContrarianSignalEngine.evaluate(
            item = FeedItem(title = title, time = "", source = "巨潮资讯法定披露", category = "业绩"),
            decision = verdict(title),
            priorRumored = false, officialDisclosure = true, volumeSpike = false
        )
        assertFalse("未 price-in 的利好不得触发出尽逻辑", v.triggered)
    }

    @Test
    fun `利空出尽需额外好于预期证据门槛更高`() {
        // 只有"强利空+已预期+落地+放量"但没有"好于预期/降幅收窄"表述 → 不触发机会
        val title = "公司正式披露年报大额亏损业绩预减营收下滑此前市场已充分预计"
        val v1 = ContrarianSignalEngine.evaluate(
            item = FeedItem(title = title, time = "", source = "巨潮资讯法定披露", category = "业绩"),
            decision = verdict(title), priorRumored = true, officialDisclosure = true, volumeSpike = true
        )
        assertFalse("缺好于预期证据不得触发利空出尽机会", v1.triggered)

        // 加上"亏损好于预期/降幅收窄" → 触发机会
        val title2 = "$title 但亏损幅度好于此前预期降幅明显收窄"
        val v2 = ContrarianSignalEngine.evaluate(
            item = FeedItem(title = title2, time = "", source = "巨潮资讯法定披露", category = "业绩"),
            decision = verdict(title2), priorRumored = true, officialDisclosure = true, volumeSpike = true
        )
        assertTrue("好于预期的坏消息触发利空出尽机会", v2.triggered)
        assertEquals(ContrarianType.利空出尽机会, v2.type)
        assertTrue("机会信号仍须标注非确定性", v2.caveat.contains("非确定") || v2.caveat.contains("参考"))
    }

    @Test
    fun `硬风险词出现时不得给出利空出尽机会`() {
        val title = "公司立案调查且退市风险亏损好于预期此前已预计放量"
        val v = ContrarianSignalEngine.evaluate(
            item = FeedItem(title = title, time = "", source = "巨潮资讯法定披露", category = "风险"),
            decision = verdict(title, category = "风险"),
            priorRumored = true, officialDisclosure = true, volumeSpike = true
        )
        assertTrue("立案/退市等硬风险不得被包装为利空出尽机会", v.type != ContrarianType.利空出尽机会)
        assertFalse("硬风险场景不应触发任何反转机会", v.triggered)
    }

    @Test
    fun `一般资讯来源字面强也不触发反转因非一手证据`() {
        val title = "公司业绩大超预期此前已普遍预计连日涨停天量成交"
        val v = ContrarianSignalEngine.evaluate(
            item = FeedItem(title = title, time = "", source = "新浪财经滚动", category = "业绩"),
            decision = verdict(title, source = "新浪财经滚动", category = "业绩"),
            priorRumored = true, officialDisclosure = true, volumeSpike = true
        )
        assertFalse("一般资讯非一手证据，不满足 C1 强证据", v.triggered)
        assertTrue("应指出强证据不足", v.missingConditions.any { it.contains("强") || it.contains("一手") })
    }

    @Test
    fun `证据不足时不触发并说明缺少条件`() {
        val title = "公司公告业绩增长"
        val v = ContrarianSignalEngine.evaluate(
            item = FeedItem(title = title, time = "", source = "新浪财经滚动", category = "资讯"),
            decision = verdict(title, source = "新浪财经滚动", category = "资讯"),
            priorRumored = false, officialDisclosure = false, volumeSpike = false
        )
        assertFalse("弱证据不触发", v.triggered)
        assertEquals(ContrarianType.无, v.type)
        assertTrue("应说明缺少条件", v.missingConditions.isNotEmpty())
    }

    @Test
    fun `传闻阶段而非落地阶段不构成出尽信号`() {
        val title = "市场传闻公司将获大额补贴此前已多次炒作放量"
        val v = ContrarianSignalEngine.evaluate(
            item = FeedItem(title = title, time = "", source = "巨潮资讯法定披露", category = "政策"),
            decision = verdict(title, category = "政策"),
            priorRumored = true, officialDisclosure = false, volumeSpike = true
        )
        assertFalse("传闻阶段未落地不触发", v.triggered)
        assertTrue("应指出缺正式落地条件", v.missingConditions.any { it.contains("落地") || it.contains("正式") })
    }
}
