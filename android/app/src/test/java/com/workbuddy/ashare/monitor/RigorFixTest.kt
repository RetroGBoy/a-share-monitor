package com.workbuddy.ashare.monitor

import com.workbuddy.ashare.monitor.core.network.DynamicFeedApi
import com.workbuddy.ashare.monitor.domain.analysis.Direction
import com.workbuddy.ashare.monitor.domain.analysis.decideText
import org.junit.Assert.*
import org.junit.Test

/**
 * 严谨性修复的"先验证"测试。
 * 复现验收报告指出的金融硬伤：DecisionEngine 在零方向证据时用 pos>=neg 强行判「正面」，
 * 制造伪确定性（把"召开董事会"这类无信息事实说成"确定性较高的正向催化"）。
 */
class RigorFixTest {

    @Test
    fun `无方向证据的事实陈述不应被强行判为正面`() {
        val v = decideText("某公司于近日召开董事会会议并审议年度报告", DynamicFeedApi.SOURCE_CNINFO)
        assertEquals("零方向证据必须判分化，而非伪正面", Direction.分化, v.direction)
    }

    @Test
    fun `无方向证据不应出现确定性催化措辞`() {
        val v = decideText("某公司召开董事会会议", DynamicFeedApi.SOURCE_CNINFO)
        assertFalse("伪确定性措辞必须移除", v.headline.contains("确定性较高"))
    }

    @Test
    fun `分化方向措辞应诚实且非中性待核查`() {
        val v = decideText("某公司召开董事会会议", DynamicFeedApi.SOURCE_CNINFO)
        assertTrue(v.headline.contains("分化"))
        assertFalse(v.headline.contains("待核查"))
        assertFalse(v.headline.contains("中性"))
    }

    @Test
    fun `一般资讯有正面证据也不得用确定性措辞`() {
        val v = decideText("公司中标大单 业绩预增", DynamicFeedApi.SOURCE_NEWS)
        assertEquals(Direction.正面, v.direction)
        assertFalse("非一手源不得使用确定性措辞", v.headline.contains("确定性较高"))
    }

    @Test
    fun `一手强证据正面仍保留确定方向`() {
        val v = decideText("净利润预增超预期 中标大单 回购股份", DynamicFeedApi.SOURCE_CNINFO)
        assertEquals(Direction.正面, v.direction)
        assertTrue(v.headline.contains("正面"))
    }

    @Test
    fun `一手强证据负面仍保留确定方向`() {
        val v = decideText("股东清仓式减持 业绩预减 立案调查", DynamicFeedApi.SOURCE_CNINFO)
        assertEquals(Direction.负面, v.direction)
    }
}
