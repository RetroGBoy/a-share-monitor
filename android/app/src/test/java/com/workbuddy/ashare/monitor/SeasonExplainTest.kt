package com.workbuddy.ashare.monitor

import com.workbuddy.ashare.monitor.domain.analysis.Direction
import com.workbuddy.ashare.monitor.domain.analysis.explainWindow
import com.workbuddy.ashare.monitor.domain.analysis.windowExpectation
import org.junit.Assert.*
import org.junit.Test

/** 季节窗口专业解读引擎单测。 */
class SeasonExplainTest {

    @Test
    fun `explainWindow 匹配排名博弈术语`() {
        val ex = explainWindow("机构算年终账",
            listOf("自然年考核", "排名截止 12/31", "保排名/冲排名"),
            listOf("公募年度排名按自然年度统计"))
        assertTrue(ex.isNotEmpty())
        assertTrue(ex.any { it.term.contains("排名博弈") || it.term.contains("年终排名") })
        assertTrue(ex.all { it.plain.isNotBlank() && it.indicators.isNotBlank() })
    }

    @Test
    fun `explainWindow 春季躁动匹配`() {
        val ex = explainWindow("春季躁动启动", listOf("流动性宽松", "风险偏好回升"), emptyList())
        assertTrue(ex.any { it.term.contains("春季躁动") })
        assertTrue(ex.first { it.term.contains("春季躁动") }.expectation == Direction.正面)
    }

    @Test
    fun `explainWindow 无命中也返回通用解读`() {
        val ex = explainWindow("某未知窗口", listOf("随机事件"), emptyList())
        assertTrue(ex.isNotEmpty()) // 兜底保证每月有解读
    }

    @Test
    fun `windowExpectation 输出确定方向`() {
        val ex = explainWindow("春季躁动", listOf(), emptyList())
        val (dir, note) = windowExpectation(ex)
        assertEquals(Direction.正面, dir)
        assertTrue(note.isNotBlank())
        assertFalse(note.contains("待核查"))
    }

    @Test
    fun `term 含五维所需字段`() {
        val ex = explainWindow("中央经济工作会议", listOf("定调次年经济政策"), emptyList())
        assertTrue(ex.isNotEmpty())
        val t = ex.first()
        assertTrue(t.affected.isNotBlank())
        assertTrue(t.expectationNote.isNotBlank())
    }
}
