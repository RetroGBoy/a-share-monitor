package com.workbuddy.ashare.monitor

import com.workbuddy.ashare.monitor.core.model.StylePref
import com.workbuddy.ashare.monitor.core.model.StrategyIndicators
import com.workbuddy.ashare.monitor.domain.strategy.StrategyEngine
import org.junit.Assert.*
import org.junit.Test

/**
 * "超跌左侧"子策略风险纠偏（先验证）。
 * 真实回测（8786根日线）显示 left 状态次日收益 -0.157%、胜率44.2%，为全状态最差，
 * 但当前给出"3-5成分批抄底"的积极建议，缺乏数据支撑。
 */
class LeftStrategyRiskTest {

    private fun leftIndicators() = StrategyIndicators(
        price = 10.0, ma5 = 11.0, ma20 = 12.0, ma60 = 13.0,
        aboveMA20 = false, aboveMA60 = false, maBull = false, maBear = true,
        r5 = -6.0, r20 = -12.0,          // 急跌
        volRatio = 0.8,                  // 缩量
        pos60 = 10.0,                    // 60日低位
        atrPct = 1.8,                    // 波动不高 → 命中 left 条件
        style = StylePref(0.0, 0.0, 0.0)
    )

    @Test
    fun `超跌左侧应被识别为left状态`() {
        val r = StrategyEngine.evaluate(leftIndicators())
        assertEquals("left", r.stateKey)
    }

    @Test
    fun `超跌左侧仓位应下调为小仓或观望而非三五成`() {
        val r = StrategyEngine.evaluate(leftIndicators())
        // 修复目标：left 仓位上限下调，明确"统计偏弱/观察"
        val range = r.pos.range
        assertFalse("不应再给 3-5成 的积极抄底仓位", range.contains("3–5成") && !range.contains("试探"))
        assertTrue("应含风险控制措辞", range.contains("观察") || range.contains("小仓") || range.contains("谨慎") || range.contains("试探"))
    }

    @Test
    fun `超跌左侧操作建议应含数据统计偏弱警示`() {
        val r = StrategyEngine.evaluate(leftIndicators())
        val joined = r.actions.joinToString(" ")
        assertTrue("应提示统计上偏弱/需确认", joined.contains("统计") || joined.contains("偏弱") || joined.contains("观察") || joined.contains("谨慎"))
    }
}
