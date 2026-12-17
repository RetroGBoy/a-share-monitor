package com.workbuddy.ashare.monitor

import com.workbuddy.ashare.monitor.core.model.FeedItem
import com.workbuddy.ashare.monitor.core.network.DynamicFeedApi
import com.workbuddy.ashare.monitor.domain.analysis.Direction
import com.workbuddy.ashare.monitor.domain.analysis.SourceGrade
import com.workbuddy.ashare.monitor.domain.analysis.decide
import com.workbuddy.ashare.monitor.domain.analysis.decideText
import com.workbuddy.ashare.monitor.domain.analysis.gradeSource
import com.workbuddy.ashare.monitor.domain.analysis.regionOf
import org.junit.Assert.*
import org.junit.Test

/** 确定性方向决策引擎单测。 */
class DecisionEngineTest {

    @Test
    fun `gradeSource 信源核实分级`() {
        assertEquals(SourceGrade.一手法定披露, gradeSource(DynamicFeedApi.SOURCE_CNINFO))
        assertEquals(SourceGrade.一手法定披露, gradeSource("上交所公告"))
        assertEquals(SourceGrade.一般资讯, gradeSource(DynamicFeedApi.SOURCE_NEWS))
    }

    @Test
    fun `regionOf 识别海内外`() {
        assertEquals("海外", regionOf("美联储议息落地 美股大涨"))
        assertEquals("国内", regionOf("央行宣布降准"))
        assertEquals("全球联动", regionOf("美联储降息 央行跟进宽松"))
    }

    @Test
    fun `decide 正面事件给确定方向`() {
        val v = decideText("央行降准超预期 券商上涨 放量流入", DynamicFeedApi.SOURCE_CNINFO, "政策")
        assertEquals(Direction.正面, v.direction)
        assertTrue(v.headline.contains("正面"))
        assertFalse(v.headline.contains("待核查"))
        assertEquals(SourceGrade.一手法定披露, v.grade)
    }

    @Test
    fun `decide 负面事件给确定方向`() {
        val v = decideText("股东清仓式减持 业绩预减 立案调查", DynamicFeedApi.SOURCE_CNINFO, "减持")
        assertEquals(Direction.负面, v.direction)
        assertTrue(v.headline.contains("负面"))
        assertTrue(v.action.contains("减仓") || v.action.contains("止损") || v.action.contains("敞口"))
    }

    @Test
    fun `decide 五维齐全且方向确定`() {
        val v = decide(FeedItem("行业景气上行 国产替代订单突破 技术突破", "t",
            source = DynamicFeedApi.SOURCE_CNINFO, category = "资讯"))
        assertEquals(5, v.dimensions.size)
        val names = v.dimensions.map { it.name }
        assertTrue(names.containsAll(listOf("业务", "行业", "供应链", "基本面", "未来预期")))
        assertTrue(v.dimensions.all { it.direction in listOf(Direction.正面, Direction.负面, Direction.分化) })
        assertTrue(v.dominate.isNotBlank())
    }

    @Test
    fun `decide 无中性待核查结论`() {
        val v = decideText("某公司召开董事会会议")
        assertTrue(v.direction in listOf(Direction.正面, Direction.负面, Direction.分化))
        val allText = v.headline + v.dominate + v.action + v.dimensions.joinToString { it.reason }
        assertFalse(allText.contains("待核查"))
        assertFalse(allText.contains("中性待"))
    }

    @Test
    fun `decide 海外事件经传导体现在维度理由`() {
        val v = decideText("美联储加息 海外流动性收紧 美元走强")
        assertEquals("海外", v.region)
        assertTrue(v.dimensions.any { it.reason.contains("海外") || it.reason.contains("传导") })
    }
}
