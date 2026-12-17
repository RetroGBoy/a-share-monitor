package com.workbuddy.ashare.monitor

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.workbuddy.ashare.monitor.domain.analysis.NodeStrategyEngine
import com.workbuddy.ashare.monitor.domain.analysis.NodeStrategyEngine.NodeStrategyVerdict
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File

/**
 * 节点建仓策略引擎测试（先验证）。
 * 要求：方向明确、证据强度诚实分级、附样本外数据、不输出中性模糊结论。
 */
class NodeStrategyTest {
    private lateinit var root: JsonObject

    @Before
    fun load() {
        root = Gson().fromJson(File("src/main/assets/static_data.json").readText(), JsonObject::class.java)
    }

    @Test
    fun `策略数据含13个节点且节点策略键存在`() {
        val ns = root.getAsJsonObject("nodeStrategies")
        assertNotNull("应有 nodeStrategies", ns)
        assertEquals(13, ns.getAsJsonArray("items").size())
        assertTrue(ns.has("caveat") && ns.get("caveat").asString.contains("非确定性"))
    }

    @Test
    fun `每个节点都能给出方向明确的建仓板块而非中性结论`() {
        val ns = root.getAsJsonObject("nodeStrategies")
        for (el in ns.getAsJsonArray("items")) {
            val wid = el.asJsonObject.get("wid").asString
            val v: NodeStrategyVerdict = NodeStrategyEngine.verdict(root, wid)
            assertTrue("$wid 应给出明确板块", v.style.isNotBlank())
            assertTrue("$wid 应有指数名", v.index.isNotBlank())
            assertTrue("$wid 不应是中性/待核查", !v.headline.contains("中性") && !v.headline.contains("待核查"))
            assertTrue("$wid 应标注证据强度", v.evidence.isNotBlank())
            assertTrue("$wid 应给出建仓窗口", v.window.isNotBlank())
        }
    }

    @Test
    fun `仅有w9经得起去极值检验为STRONG_w5因去极值失效降为MODERATE`() {
        // w9 创业板：outP=0.016 且去最好一年 dropBestP=0.0336，稳健 → STRONG
        val w9 = NodeStrategyEngine.verdict(root, "w9")
        assertEquals("w9 应为强证据", "STRONG", w9.grade)
        assertTrue("w9 样本外超额应为正", w9.outExcess > 0)
        assertTrue("w9 证据应含去极值稳健标注", w9.evidence.contains("去极值") || w9.evidence.contains("稳健"))
        assertNotNull("w9 应透传 dropBestP", w9.dropBestP)
        assertTrue("w9 去极值 p 应 <0.05", w9.dropBestP!! < 0.05)
        assertTrue("w9 证据文案应显示去极值 p 值", w9.evidence.contains("去最好一年后 p="))

        // w5 中证500：outP=0.0479 压线显著，但去最好一年 dropBestP=0.0977 失效 → 必须降级
        val w5 = NodeStrategyEngine.verdict(root, "w5")
        assertEquals("w5 去极值后失效，应降为 MODERATE 而非 STRONG", "MODERATE", w5.grade)
        assertTrue("w5 样本外超额仍为正", w5.outExcess > 0)
        assertTrue("w5 提示应含统计边界", w5.note.contains("参考") || w5.note.contains("显著性"))

        // 任一节点若被标 STRONG，其底层 dropBestP 必须 < 0.05（客观判据不可违反）
        val ns = root.getAsJsonObject("nodeStrategies")
        for (el in ns.getAsJsonArray("items")) {
            val o = el.asJsonObject
            val p = o.getAsJsonObject("primary")
            val grade = p.get("grade")?.takeUnless { it.isJsonNull }?.asString ?: ""
            if (grade == "STRONG") {
                val drop = p.get("dropBestP")?.takeUnless { it.isJsonNull }?.asDouble
                assertNotNull("STRONG 节点必须含 dropBestP 字段", drop)
                assertTrue("${o.get("wid").asString} 标 STRONG 但去极值不显著", drop!! < 0.05)
            }
        }
    }

    @Test
    fun `样本外衰减节点必须诚实标注不可重仓`() {
        val v = NodeStrategyEngine.verdict(root, "w1") // 样本内强、样本外衰减
        assertEquals("WEAK", v.grade)
        assertTrue("衰减节点提示应警示", v.note.contains("衰减") || v.note.contains("勿") || v.note.contains("重仓") || v.note.contains("参考"))
    }

    @Test
    fun `未知节点返回空结果不崩溃`() {
        val v = NodeStrategyEngine.verdict(root, "w999")
        assertTrue(v.style.isEmpty())
    }
}
