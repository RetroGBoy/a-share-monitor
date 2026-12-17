package com.workbuddy.ashare.monitor

import com.workbuddy.ashare.monitor.core.model.CompanyNotice
import com.workbuddy.ashare.monitor.core.model.Holding
import com.workbuddy.ashare.monitor.core.ocr.extractCodes
import com.workbuddy.ashare.monitor.core.ocr.isAShareCode
import com.workbuddy.ashare.monitor.core.ocr.normalizeOcrText
import com.workbuddy.ashare.monitor.core.ocr.parseHoldingsFromText
import com.workbuddy.ashare.monitor.domain.analysis.*
import org.junit.Assert.*
import org.junit.Test

/** 持仓体检模块纯逻辑单测（JVM，无需模拟器）。 */
class PortfolioLogicTest {

    /* ===== OCR 文本解析 ===== */
    @Test fun `normalize fullwidth digits and spaces`() {
        val n = normalizeOcrText("贵州茅台 ６００５１９　持仓 １００ 股")
        assertTrue(n.contains("600519"))
        assertTrue(n.contains("100"))
    }

    @Test fun `isAShareCode accepts valid prefixes only`() {
        assertTrue(isAShareCode("600519"))
        assertTrue(isAShareCode("000001"))
        assertTrue(isAShareCode("300750"))
        assertTrue(isAShareCode("688981"))
        assertFalse(isAShareCode("123456"))      // 非法前缀
        assertFalse(isAShareCode("60051"))       // 位数不足
        assertFalse(isAShareCode("6005190"))     // 位数超出
    }

    @Test fun `extractCodes dedupes and filters`() {
        val text = "600519 贵州茅台\n000001 平安银行 20261216 300750 宁德时代 600519"
        val codes = extractCodes(text)
        assertTrue(codes.contains("600519"))
        assertTrue(codes.contains("000001"))
        assertTrue(codes.contains("300750"))
        assertEquals(3, codes.size)             // 600519 去重，8位日期不入
    }

    @Test fun `parseHoldings extracts code name qty cost`() {
        val text = """
            持仓明细
            贵州茅台 600519 数量 100 成本 1500.00
            宁德时代 300750 200 180.50
        """.trimIndent()
        val h = parseHoldingsFromText(text)
        assertEquals(2, h.size)
        constA(h.first { it.code == "600519" }, "贵州茅台", 100.0, 1500.0)
        constA(h.first { it.code == "300750" }, "宁德时代", 200.0, 180.5)
    }

    private fun constA(h: Holding, name: String, qty: Double, cost: Double) {
        assertEquals(name, h.name)
        assertEquals(qty, h.qty, 0.01)
        assertEquals(cost, h.cost, 0.01)
        assertEquals("ocr", h.source)
    }

    @Test fun `parseHoldings empty on no valid code`() {
        assertTrue(parseHoldingsFromText("今日天气晴朗 无持仓截图").isEmpty())
    }

    /* ===== 政策规则匹配 ===== */
    @Test fun `matchRules finds rate cut by keyword`() {
        val rules = matchRules("央行宣布降准并下调LPR")
        assertTrue(rules.isNotEmpty())
        assertEquals("rate_cut", rules.first().key)
    }

    @Test fun `matchRules finds semiconductor policy`() {
        val rules = matchRules("大基金三期支持半导体国产替代")
        assertTrue(rules.any { it.key == "industry_subsidy" })
    }

    @Test fun `matchRules empty on unrelated text`() {
        assertTrue(matchRules("今天食堂有红烧肉").isEmpty())
    }

    /* ===== 影响分析推演 ===== */
    @Test fun `analyzeImpact produces conditional direction and basis`() {
        val h = Holding("600519", "贵州茅台", 100.0, 1500.0)
        val rule = POLICY_RULES.first { it.key == "rate_cut" }
        val a = analyzeImpact(h, rule, "降准利好券商和成长股")
        assertTrue(a.direction.isNotEmpty())
        assertTrue(a.paths.size >= 3)
        assertTrue(a.strategy.contains("T+1"))        // 硬性规则在策略里体现
        assertTrue(a.basis.contains("非实时新闻"))      // 明确标注推演属性
        assertEquals("600519", a.holdingCode)
    }

    @Test fun `neutralImpact gives deterministic direction no neutral`() {
        val a = neutralImpact(Holding("000001", "平安银行"), "某地方补贴")
        assertTrue(a.direction in listOf("正面", "负面", "分化"))
        assertFalse(a.direction.contains("待核查"))
        assertTrue(a.dimensionsLooksDeterministic())
        assertTrue(a.basis.contains("非实时"))
    }

    private fun com.workbuddy.ashare.monitor.core.model.ImpactAnalysis.dimensionsLooksDeterministic(): Boolean =
        relatedTags.isNotEmpty() && relatedTags.all { it.contains("正面") || it.contains("负面") || it.contains("分化") }

    /* ===== 产业链关键环节筛选 ===== */
    @Test fun `screenChains by lens`() {
        val all = screenChains("全部")
        val bottleneck = screenChains("卡脖子")
        assertTrue(all.size > bottleneck.size)
        assertTrue(bottleneck.isNotEmpty())
        assertTrue(bottleneck.all { it.lens == "卡脖子" })
    }

    @Test fun `screenChains by keyword`() {
        val r = screenChains("全部", "光模块")
        assertEquals(1, r.size)
        assertEquals("利润池", r.first().lens)
    }

    @Test fun `screenChains covers required lenses`() {
        val lenses = CHAIN_LINKS.map { it.lens }.toSet()
        assertTrue(lenses.contains("卡脖子"))
        assertTrue(lenses.contains("利润池"))
        assertTrue(lenses.contains("资源占位"))
        assertTrue(lenses.contains("国产替代"))
    }

    @Test fun `tagHoldings matches chain by name`() {
        val tags = tagHoldings(listOf(Holding("300750", "宁德时代"), Holding("600519", "贵州茅台")))
        assertTrue(tags["300750"]!!.any { it.contains("新能源车") || it.contains("动力电池") })
    }

    /* ===== 公告影响归类 ===== */
    @Test fun `notice impact hint categorized`() {
        assertEquals(true, CompanyNotice(title = "业绩预增公告").impactHint().contains("正面"))
        assertEquals(true, CompanyNotice(title = "股东减持计划").impactHint().contains("负面"))
        assertEquals(true, CompanyNotice(title = "重大资产重组").impactHint() == "正面")
    }
}
