package com.workbuddy.ashare.monitor

import com.workbuddy.ashare.monitor.domain.analysis.FakeSignalType
import com.workbuddy.ashare.monitor.domain.analysis.TechnicalFakeEngine
import org.junit.Assert.*
import org.junit.Test

/**
 * 技术识假引擎测试（先验证）。
 * 只实现能真实计算的顶背离（MACD动能+价格位置+量能三条件过滤），大单对倒诚实标注需L2数据。
 */
class TechnicalFakeTest {

    @Test
    fun `高位缩量顶背离判疑似假突破`() {
        // pos60=88(高位), macd顶背离=true, 缩量(volRatio=0.7)
        val v = TechnicalFakeEngine.evaluate(pos60 = 88.0, macdTopDivergence = true, volRatio = 0.7, maTurningDown = true)
        assertEquals("高位+背离+缩量应判疑似假突破", FakeSignalType.疑似假突破, v.type)
        assertTrue("应提示减仓参考", v.advice.contains("减仓") || v.advice.contains("警惕"))
    }

    @Test
    fun `低位顶背离不判假突破只作洗盘观察`() {
        val v = TechnicalFakeEngine.evaluate(pos60 = 25.0, macdTopDivergence = true, volRatio = 0.9, maTurningDown = false)
        assertNotEquals("低位背离不应判假突破", FakeSignalType.疑似假突破, v.type)
    }

    @Test
    fun `放量突破不算假突破`() {
        val v = TechnicalFakeEngine.evaluate(pos60 = 85.0, macdTopDivergence = false, volRatio = 1.8, maTurningDown = false)
        assertNotEquals("无背离且放量不算假突破", FakeSignalType.疑似假突破, v.type)
    }

    @Test
    fun `高位背离但均线仍上行降级为观察`() {
        val v = TechnicalFakeEngine.evaluate(pos60 = 82.0, macdTopDivergence = true, volRatio = 0.8, maTurningDown = false)
        assertNotEquals("均线未拐头不应直接判假突破", FakeSignalType.疑似假突破, v.type)
    }

    @Test
    fun `大单对倒诚实标注需L2数据`() {
        val v = TechnicalFakeEngine.evaluate(pos60 = 50.0, macdTopDivergence = false, volRatio = 1.0, maTurningDown = false)
        assertTrue("必须标注大单对倒需L2数据", v.l2Note.contains("Level-2") || v.l2Note.contains("L2") || v.l2Note.contains("逐笔"))
        assertTrue("必须声明无法自动研判", v.l2Note.contains("无法") || v.l2Note.contains("不具备"))
    }

    @Test
    fun `顶背离结论必含证伪边界`() {
        val v = TechnicalFakeEngine.evaluate(pos60 = 88.0, macdTopDivergence = true, volRatio = 0.7, maTurningDown = true)
        assertTrue("须声明非做空依据/可能钝化", v.caveat.contains("钝化") || v.caveat.contains("非") || v.caveat.contains("主升"))
    }

    @Test
    fun `从真实日线计算MACD顶背离`() {
        // 构造价格创新高但DIF走低的经典顶背离序列
        val kline = TechnicalFakeTestData.topDivergenceKline()
        val d = TechnicalFakeEngine.detectMacdTopDivergence(kline)
        assertTrue("应检出MACD顶背离", d)
    }
}

/** 顶背离测试日线构造：两段上升，第二段价格更高但MACD动能更弱。 */
object TechnicalFakeTestData {
    fun topDivergenceKline(): List<List<Any>> {
        // 行格式: [date, open, low, high, close, volume, amount]
        // 用简洁的合成序列：先涨到高点A，回调，再涨到更高点B，但B附近涨幅趋缓(动能弱)
        val closes = mutableListOf<Double>()
        // 第一段：缓慢爬升到 100
        for (i in 0..39) closes.add(60.0 + i * 1.0)      // 60 -> 99
        // 回调
        for (i in 0..14) closes.add(99.0 - i * 1.2)      // 99 -> 82
        // 第二段：涨到更高 108，但用更多天数(动能弱)
        for (i in 0..49) closes.add(82.0 + i * 0.52)     // 82 -> 107.5
        return closes.mapIndexed { idx, c ->
            val vol = 1000000.0
            listOf("2025-${String.format("%02d", idx / 28 + 1)}-${String.format("%02d", idx % 28 + 1)}", c, c - 0.5, c + 0.5, c, vol, c * vol)
        }
    }
}
