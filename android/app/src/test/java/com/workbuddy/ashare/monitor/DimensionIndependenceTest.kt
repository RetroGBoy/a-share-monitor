package com.workbuddy.ashare.monitor

import com.workbuddy.ashare.monitor.domain.analysis.Direction
import com.workbuddy.ashare.monitor.domain.analysis.judgeDimensions
import org.junit.Assert.*
import org.junit.Test

/**
 * 维度独立性（先验证）测试。
 * 复现验收报告缺陷 2「维度幻觉」：五维全部以全局 score 打底，
 * 一条含"中标"的新闻会让基本面/供应链等无关维度一起变正面（同一词被数五次）。
 */
class DimensionIndependenceTest {

    private fun dim(text: String, name: String): Direction =
        judgeDimensions(text, "国内").first { it.name == name }.direction

    @Test
    fun `纯中标新闻不应把基本面维度带成正面`() {
        // 只有"中标"（业务正面），没有任何财务/业绩词 → 基本面应「分化」(无本维度证据)
        // 当前实现用全局 score 打底会把基本面也判正面 → 失败
        assertEquals("基本面无证据不应跟随全局情绪", Direction.分化,
            dim("公司中标一枚重大订单", "基本面"))
    }

    @Test
    fun `营收增长但毛利率下滑应呈现业务正基本面负的张力`() {
        val dims = judgeDimensions("公司营收大幅增长 但毛利率下滑 现金流恶化", "国内")
        val biz = dims.first { it.name == "业务" }.direction
        val fund = dims.first { it.name == "基本面" }.direction
        assertEquals(Direction.正面, biz)
        assertEquals(Direction.负面, fund)
    }

    @Test
    fun `纯供应链事件不应把未来预期维度带成正面`() {
        assertEquals("未来预期无证据不应跟随全局", Direction.分化,
            dim("上游芯片供货紧缺 公司积极扩产应对", "未来预期"))
    }

    @Test
    fun `五维各自有证据时应能独立判定`() {
        val dims = judgeDimensions("订单突破 行业景气复苏 国产替代加速 净利润预增 新技术渗透率提升", "国内")
        assertTrue("五维应全部有方向证据", dims.all { it.direction == Direction.正面 })
    }
}
