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
    fun `w5和w9样本外稳健节点被标记为强证据`() {
        for (wid in listOf("w5", "w9")) {
            val v = NodeStrategyEngine.verdict(root, wid)
            assertEquals("$wid 应为强证据", "STRONG", v.grade)
            assertTrue("$wid 样本外超额应为正", v.outExcess > 0)
            assertTrue("$wid 提示应含统计边界", v.note.contains("样本外") || v.note.contains("非确定性") || v.note.contains("参考"))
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
