package com.workbuddy.ashare.monitor

import com.workbuddy.ashare.monitor.domain.analysis.*
import org.junit.Assert.*
import org.junit.Test

/**
 * 周期尾数 × 规律综合评分引擎测试。
 * 锚点：7指数交叉验证位置分位(低+24.3%/高-9.5%)、13节点样本外、36年月度统计。
 */
class CycleTailRegimeTest {

    @Test
    fun `位置分位_低分位正分高分位负分`() {
        val low = CycleTailRegimeEngine.scorePosition(15.0)!!
        val high = CycleTailRegimeEngine.scorePosition(90.0)!!
        assertTrue("低分位应为正", low > 0)
        assertTrue("高分位应为负", high < 0)
        assertTrue("低分位分应高于高分位", low > high)
    }

    @Test
    fun `位置分位映射单调递减`() {
        val p10 = CycleTailRegimeEngine.scorePosition(10.0)!!
        val p50 = CycleTailRegimeEngine.scorePosition(50.0)!!
        val p90 = CycleTailRegimeEngine.scorePosition(90.0)!!
        assertTrue(p10 > p50 && p50 > p90)
    }

    @Test
    fun `位置分位缺数据返回null`() {
        assertNull(CycleTailRegimeEngine.scorePosition(null))
    }

    @Test
    fun `节点STRONG显著高胜率得高分`() {
        val s = CycleTailRegimeEngine.scoreNode("STRONG", 81.8, 0.016)!! // w9原型
        val weak = CycleTailRegimeEngine.scoreNode("WEAK", 36.4, 0.95)!!  // w1原型
        assertTrue("STRONG应显著高于WEAK", s > weak)
    }

    @Test
    fun `月度高胜率正分低胜率负分`() {
        assertTrue(CycleTailRegimeEngine.scoreMonth(75.0)!! > 0)  // 2月
        assertTrue(CycleTailRegimeEngine.scoreMonth(44.4)!! < 0)  // 10月
    }

    @Test
    fun `相位春夏正秋冬负`() {
        assertTrue(CycleTailRegimeEngine.scorePhase("spring")!! > 0)
        assertTrue(CycleTailRegimeEngine.scorePhase("winter")!! < 0)
    }

    @Test
    fun `硬风险一票否决转谨慎`() {
        val v = CycleTailRegimeEngine.evaluate(RegimeInput(
            posPercentile = 10.0, nodeOutWin = 81.8, nodeGrade = "STRONG",
            monthWinRate = 75.0, cyclePhase = "spring", hasHardRisk = true))
        assertEquals(RegimeBias.谨慎, v.bias)
        assertTrue(v.factors.any { it.name == "硬风险" })
    }

    @Test
    fun `全因子偏多输出积极`() {
        val v = CycleTailRegimeEngine.evaluate(RegimeInput(
            posPercentile = 10.0, nodeOutWin = 81.8, nodeOutP = 0.016, nodeGrade = "STRONG",
            monthWinRate = 75.0, cyclePhase = "spring"))
        assertEquals(RegimeBias.积极, v.bias)
        assertTrue(v.score >= 30)
        assertTrue(v.suggestion.contains("回踩") || v.suggestion.contains("不追高"))
    }

    @Test
    fun `全因子偏空输出谨慎`() {
        val v = CycleTailRegimeEngine.evaluate(RegimeInput(
            posPercentile = 92.0, nodeOutWin = 36.4, nodeOutP = 0.95, nodeGrade = "WEAK",
            monthWinRate = 44.4, cyclePhase = "winter"))
        assertEquals(RegimeBias.谨慎, v.bias)
        assertTrue(v.score <= -20)
    }

    @Test
    fun `缺失因子归一化不被拉低`() {
        // 只有位置分位(低分位强正)，其余缺失：仍应偏积极，不被缺失的中性化
        val v = CycleTailRegimeEngine.evaluate(RegimeInput(posPercentile = 5.0))
        assertEquals(RegimeBias.积极, v.bias)
        assertEquals(1, v.factors.size)
    }

    @Test
    fun `完全无数据给中性偏谨慎不臆断`() {
        val v = CycleTailRegimeEngine.evaluate(RegimeInput())
        assertEquals(RegimeBias.中性偏谨慎, v.bias)
        assertTrue(v.factors.isEmpty())
    }

    @Test
    fun `诚实边界声明非收益承诺`() {
        val v = CycleTailRegimeEngine.evaluate(RegimeInput(posPercentile = 10.0))
        assertTrue(v.caveat.contains("非收益承诺") || v.caveat.contains("非买卖点"))
        assertTrue(v.caveat.contains("不代下单"))
    }

    @Test
    fun `位置分位_从真实日线月末聚合算`() {
        // 6个月月末收盘 10,12,14,16,18,20：当前在最高 → 分位100
        val kl = listOf(
            listOf("2026-01-05", 10, 10, 10, 10.0, 1),
            listOf("2026-01-20", 10, 10, 10, 10.5, 1),
            listOf("2026-02-18", 10, 10, 10, 12.0, 1),
            listOf("2026-03-18", 10, 10, 10, 14.0, 1),
            listOf("2026-04-18", 10, 10, 10, 16.0, 1),
            listOf("2026-05-18", 10, 10, 10, 18.0, 1),
            listOf("2026-06-18", 10, 10, 10, 20.0, 1)
        ) // 1月被20日覆盖为10.5
        val p = CycleTailRegimeEngine.percentileFromKline(kl, windowMonths = 6)!!
        assertEquals(100.0, p, 0.01)
    }

    @Test
    fun `位置分位_低位正确`() {
        // 月末收盘 20,18,16,14,12,10：当前最低 → 分位0
        val kl = (0..5).map { i ->
            listOf("2026-0${i + 1}-18", 10, 10, 10, (20 - 2 * i).toDouble(), 1)
        }
        val p = CycleTailRegimeEngine.percentileFromKline(kl, windowMonths = 6)!!
        assertEquals(0.0, p, 0.01)
    }

    @Test
    fun `位置分位_数据不足返回null`() {
        val kl = listOf(listOf("2026-01-18", 10, 10, 10, 10.0, 1))
        assertNull(CycleTailRegimeEngine.percentileFromKline(kl))
    }

    @Test
    fun `加权总分在合理区间`() {
        val v = CycleTailRegimeEngine.evaluate(RegimeInput(
            posPercentile = 55.0, nodeOutWin = 63.6, nodeOutP = 0.04, nodeGrade = "MODERATE",
            monthWinRate = 52.8, cyclePhase = "autumn"))
        assertTrue(v.score in -100..100)
    }
}
