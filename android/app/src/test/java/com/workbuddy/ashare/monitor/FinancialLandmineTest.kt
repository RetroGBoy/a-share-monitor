package com.workbuddy.ashare.monitor

import com.workbuddy.ashare.monitor.core.model.FinancialMetrics
import com.workbuddy.ashare.monitor.domain.analysis.FinancialLandmineEngine
import com.workbuddy.ashare.monitor.domain.analysis.LandmineType
import org.junit.Assert.*
import org.junit.Test

/**
 * 财报排雷引擎测试（先验证）。
 * 三项逻辑硬伤：存贷双高 / 商誉净资产占比过高 / 经营现金流连续为负。
 * 要求：单项命中给提示，多项共振升级；康美真实数据复盘应判高风险；数据缺失不误判；结论必含诚实边界。
 */
class FinancialLandmineTest {

    private fun metrics(
        monetary: Double? = 1e8, debt: Double? = 1e8, equity: Double = 1e9,
        goodwill: Double? = 0.0, ocf: Double? = 1e8, prevOcf: Double? = 1e8
    ) = FinancialMetrics(
        code = "600000", name = "测试", reportDate = "2025-12-31",
        monetaryFunds = monetary, interestBearingDebt = debt, totalEquity = equity,
        goodwill = goodwill, operatingCashFlow = ocf, prevOperatingCashFlow = prevOcf,
        source = "东方财富财报"
    )

    @Test
    fun `存贷双高被识别`() {
        // 货币资金占净资产 80%，有息负债占净资产 70% —— 双高
        val v = FinancialLandmineEngine.screen(metrics(monetary = 8e8, debt = 7e8, equity = 1e9))
        assertTrue("应命中存贷双高", v.risks.contains(LandmineType.存贷双高))
    }

    @Test
    fun `商誉占净资产超过30被识别`() {
        // 商誉 4 亿 / 净资产 10 亿 = 40%
        val v = FinancialLandmineEngine.screen(metrics(goodwill = 4e8, equity = 1e9))
        assertTrue("应命中商誉过高", v.risks.contains(LandmineType.商誉过高))
    }

    @Test
    fun `经营现金流连续两年为负被识别`() {
        val v = FinancialLandmineEngine.screen(metrics(ocf = -2e8, prevOcf = -1.5e8))
        assertTrue("应命中现金流连负", v.risks.contains(LandmineType.现金流连负))
    }

    @Test
    fun `健康公司无雷`() {
        // 货币资金占净资产 20%，有息负债 10%，无商誉，经营现金流连续为正
        val v = FinancialLandmineEngine.screen(metrics(monetary = 2e8, debt = 1e8, equity = 1e9, goodwill = 0.0, ocf = 3e8, prevOcf = 2.5e8))
        assertEquals("健康公司应无雷", LandmineType.无, v.risks.singleOrNull() ?: LandmineType.无)
        assertTrue("应为低风险", v.riskLevel == "低" || v.riskLevel == "数据不足")
    }

    @Test
    fun `康美式三项共振判高风险`() {
        // 康美 2018：货币资金399亿、有息负债347亿、净资产约334亿、经营现金流连续两年大额为负
        val v = FinancialLandmineEngine.screen(
            metrics(monetary = 399e8, debt = 347e8, equity = 334e8, goodwill = 0.0, ocf = -31.9e8, prevOcf = -48.4e8)
        )
        assertTrue("应命中存贷双高", v.risks.contains(LandmineType.存贷双高))
        assertTrue("应命中现金流连负", v.risks.contains(LandmineType.现金流连负))
        assertTrue("多项共振应判高风险", v.riskLevel == "高")
    }

    @Test
    fun `数据缺失不误判为有雷`() {
        val v = FinancialLandmineEngine.screen(metrics(monetary = null, debt = null, ocf = null, prevOcf = null))
        assertFalse("缺数据不得命中存贷双高", v.risks.contains(LandmineType.存贷双高))
        assertFalse("缺数据不得命中现金流连负", v.risks.contains(LandmineType.现金流连负))
        assertTrue("应提示数据不足", v.dataSufficient == false || v.riskLevel == "数据不足")
    }

    @Test
    fun `结论必含诚实边界`() {
        val v = FinancialLandmineEngine.screen(metrics(monetary = 8e8, debt = 7e8))
        assertTrue("须声明降低概率非保证", v.caveat.contains("概率") || v.caveat.contains("不能保证") || v.caveat.contains("降低"))
        assertTrue("须提示看多年/对比同行", v.caveat.contains("同行") || v.caveat.contains("年"))
    }
}
