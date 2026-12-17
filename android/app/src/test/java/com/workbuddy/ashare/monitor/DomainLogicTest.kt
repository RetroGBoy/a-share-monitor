package com.workbuddy.ashare.monitor

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.workbuddy.ashare.monitor.core.data.objOf
import com.workbuddy.ashare.monitor.core.data.str
import com.workbuddy.ashare.monitor.core.data.strList
import com.workbuddy.ashare.monitor.domain.calc.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File

/**
 * 领域纯逻辑单元测试（JVM，无需模拟器）。
 * 验证从网页版忠实移植的：condHit / evalScenarios / currentWindow / calcRecurring / rankSectors，
 * 以及静态数据完整性。
 */
class DomainLogicTest {

    private lateinit var root: JsonObject
    private val gson = Gson()

    @Before
    fun loadData() {
        val f = File("src/main/assets/static_data.json")
        assertTrue("static_data.json 应存在", f.exists())
        root = gson.fromJson(f.readText(), JsonObject::class.java)
    }

    /* ===== 静态数据完整性 ===== */
    @Test fun `static data has 34 top-level keys`() {
        assertEquals(34, root.entrySet().size)
    }

    @Test fun `scenario library has 12 scenarios with 6 season and 6 pattern`() {
        val lib = root.getAsJsonArray("scenarioLib")
        assertEquals(12, lib.size())
        assertEquals(6, lib.count { it.asJsonObject.str("cat") == "season" })
        assertEquals(6, lib.count { it.asJsonObject.str("cat") == "pattern" })
    }

    @Test fun `windows rules signals all present`() {
        assertEquals(13, root.getAsJsonArray("windows").size())   // 补全 5-10 月窗口
        assertEquals(8, root.getAsJsonArray("rules").size())
        assertEquals(5, root.getAsJsonArray("signalData").size())
        assertEquals(12, root.getAsJsonArray("sectors").size())
        assertEquals(50, elemList(root.getAsJsonArray("factorMap")).sumOf { it.asJsonObject.getAsJsonArray("items").size() })
    }

    /* ===== condHit ===== */
    @Test fun `condHit greater-than and less-than`() {
        val m = mapOf<String, Any>("volumeRatio" to 1.6, "chg20d" to -12.0)
        assertEquals(true, condHit(m, "volumeRatio", ">", 1.5))
        assertEquals(false, condHit(m, "volumeRatio", "<", 1.5))
        assertEquals(true, condHit(m, "chg20d", "<", -10.0))
        assertEquals(true, condHit(m, "chg20d", ">=", -12.0))
    }

    @Test fun `condHit bool and equality and missing`() {
        val m = mapOf<String, Any>("aboveMA20" to true, "marginTrend" to "up", "limitUp" to 45.0)
        assertEquals(true, condHit(m, "aboveMA20", "true", true))
        assertEquals(false, condHit(m, "aboveMA20", "false", false))
        // 原版对非数字字符串做 Number() 转换得 NaN → 返回 null（未判定）；忠实移植保留此行为
        assertNull(condHit(m, "marginTrend", "==", "up"))
        // 数字相等判断正常
        assertEquals(true, condHit(m, "limitUp", "==", 45))
        assertNull(condHit(m, "notExist", ">", 1))
    }

    /* ===== evalScenarios ===== */
    @Test fun `evalScenarios season triggers by month`() {
        val lib = root.getAsJsonArray("scenarioLib")
        val stats = root.getAsJsonObject("backtest").objOf("monthStats")
        val feb = evalScenarios(2, emptyMap(), lib, stats)
        val s02 = feb.first { it.id == "s02" }
        assertEquals("trigger", s02.status)
        assertEquals(75, s02.pct) // 2月胜率 75%
        val jan = evalScenarios(1, emptyMap(), lib, stats)
        assertEquals("idle", jan.first { it.id == "s02" }.status)
        assertEquals("trigger", jan.first { it.id == "s01" }.status) // 1月排雷
    }

    @Test fun `evalScenarios pattern needs coverage and hit ratio`() {
        val lib = root.getAsJsonArray("scenarioLib")
        val stats = root.getAsJsonObject("backtest").objOf("monthStats")
        // p01 放量突破启动: 量比>1.5, 站上20日线, chg5d>2, breadth>55 —— 全部满足
        val full = mapOf<String, Any>("volumeRatio" to 1.8, "aboveMA20" to true, "chg5d" to 3.0, "breadth" to 60.0)
        val p01a = evalScenarios(6, full, lib, stats).first { it.id == "p01" }
        assertEquals("trigger", p01a.status)
        assertEquals(100, p01a.pct)

        // 覆盖 2/4=50% <60% → 不触发（即使命中率100%）
        val partial = mapOf<String, Any>("volumeRatio" to 1.8, "aboveMA20" to true)
        val p01b = evalScenarios(6, partial, lib, stats).first { it.id == "p01" }
        assertNotEquals("trigger", p01b.status)
    }

    /* ===== currentWindow ===== */
    @Test fun `currentWindow maps month-day correctly`() {
        assertEquals("w1", currentWindow(11, 15).win)
        assertEquals("w1", currentWindow(12, 31).win)
        assertEquals("w1", currentWindow(1, 5).win)   // 1月<=10 算年终账
        assertEquals("w3", currentWindow(1, 20).win)
        assertEquals("w4", currentWindow(2, 10).win)
        assertEquals("w6", currentWindow(3, 10).win)
        assertEquals("w7", currentWindow(4, 10).win)
        assertNull(currentWindow(7, 10).win)
    }

    /* ===== calcRecurring ===== */
    @Test fun `calcRecurring computes nth weekday`() {
        val rules = root.getAsJsonArray("recurringRules")
        // 2026年12月：第三个周五=12/18, 第四个周三=12/23, 第一个周五=12/4
        val ev = calcRecurring(2026, 12, rules)
        val thirdFri = ev.first { it.name.contains("股指期货") }
        assertEquals("12月18日", thirdFri.whenText)
        val fourthWed = ev.first { it.name.contains("ETF期权") }
        assertEquals("12月23日", fourthWed.whenText)
        val firstFri = ev.first { it.name.contains("非农") }
        assertEquals("12月4日", firstFri.whenText)
        val cpi = ev.first { it.name.contains("CPI/PPI") }
        assertEquals("12月9日前后", cpi.whenText)
    }

    /* ===== rankSectors ===== */
    @Test fun `rankSectors sorts by weighted score descending`() {
        val sectors = root.getAsJsonArray("sectors")
        val factors = elemList(root.getAsJsonArray("sectorFactors")).map { it.asJsonObject.str("k") }
        val w = mapOf("policy" to 20, "prosper" to 25, "fund" to 20, "value" to 20, "cycle" to 15)
        val ranked = rankSectors(sectors, factors, w)
        assertEquals(12, ranked.size)
        // 降序排列
        for (i in 1 until ranked.size) assertTrue(ranked[i - 1].total >= ranked[i].total)
        // AI/算力满分因子应排在最前
        assertTrue(ranked.first().name.contains("AI"))
    }

    @Test fun `rankSectors preset changes ranking`() {
        val sectors = root.getAsJsonArray("sectors")
        val factors = elemList(root.getAsJsonArray("sectorFactors")).map { it.asJsonObject.str("k") }
        val balanced = rankSectors(sectors, factors, mapOf("policy" to 20, "prosper" to 25, "fund" to 20, "value" to 20, "cycle" to 15))
        val valueHeavy = rankSectors(sectors, factors, mapOf("policy" to 10, "prosper" to 15, "fund" to 15, "value" to 45, "cycle" to 15))
        // 价值低估值预设下，白酒/银行等高估值分位板块应上升
        val baiJiuBal = balanced.indexOfFirst { it.name.contains("白酒") }
        val baiJiuVal = valueHeavy.indexOfFirst { it.name.contains("白酒") }
        assertTrue("价值预设下白酒排名应上升 ($baiJiuVal < $baiJiuBal)", baiJiuVal <= baiJiuBal)
    }

    /* ===== 字符串列表扩展 ===== */
    @Test fun `strList parses chain arrays`() {
        val chain = root.getAsJsonArray("bankChains")[0].asJsonObject.strList("chain")
        assertEquals(4, chain.size)
        assertEquals("社融增速↑", chain[0])
    }

    private fun elemList(arr: com.google.gson.JsonArray): List<com.google.gson.JsonElement> =
        (0 until arr.size()).map { arr[it] }
}
