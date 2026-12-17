package com.workbuddy.ashare.monitor.domain.analysis

import com.google.gson.JsonElement
import com.google.gson.JsonObject

/**
 * 节点建仓策略引擎。
 *
 * 基于 18 个真实宽基/行业指数的历史回测（样本内≤2015 选优 → 样本外≥2016 验证 +
 * t 检验），为每个季节窗口节点给出"节点前建什么仓"的方向明确建议。
 *
 * 金融严谨性纪律：
 * - 方向明确（用户要求不要"中性待核查"）：每个节点都给出具体板块/指数。
 * - 但证据强度诚实分级：STRONG（样本外显著且经得起去极值检验）/ MODERATE（弱稳健）/ WEAK（样本外衰减）。
 * - STRONG 客观判据：outP<0.05 且 dropBestP<0.05（去掉超额最高一年后仍显著），杜绝"压线显著"被包装成稳健。
 * - WEAK 明确提示"仅观察、勿据此重仓"，绝不把样本内过拟合包装成确定性规律。
 */
object NodeStrategyEngine {

    data class NodeStrategyVerdict(
        val wid: String,
        val style: String,       // 板块风格，如"中盘/成长/金融"
        val index: String,       // 代表性指数，如"中证500"
        val window: String,      // 建仓→平仓窗口
        val headline: String,    // 方向明确的建议标题
        val evidence: String,    // 证据强度文案
        val note: String,        // 诚实边界提示
        val grade: String,       // STRONG / MODERATE / WEAK
        val inExcess: Double,
        val outExcess: Double,
        val outWin: Double,
        val outP: Double?,
        val dropBestP: Double? = null,   // 去掉超额最高一年后的 t 检验 p 值，STRONG 判据
        val alts: List<String> = emptyList(),
    )

    private fun JsonObject.s(key: String): String =
        this.get(key)?.takeUnless { it.isJsonNull }?.asString ?: ""

    private fun JsonObject.d(key: String): Double =
        this.get(key)?.takeUnless { it.isJsonNull }?.asDouble ?: 0.0

    private fun JsonObject.dn(key: String): Double? =
        this.get(key)?.takeUnless { it.isJsonNull }?.asDouble

    /** 从 nodeStrategies 子对象直接生成结论（供 UI 层用 StaticRepo.obj("nodeStrategies") 调用）。 */
    fun verdictFromNs(ns: JsonObject?, wid: String): NodeStrategyVerdict = verdictOf(ns, wid)

    /** 根据节点 id 生成建仓策略结论。数据来自 static_data.json 的 nodeStrategies。 */
    fun verdict(root: JsonObject, wid: String): NodeStrategyVerdict {
        val ns = root.takeIf { it.has("nodeStrategies") }?.getAsJsonObject("nodeStrategies")
            ?: return empty(wid)
        return verdictOf(ns, wid)
    }

    private fun verdictOf(ns: JsonObject?, wid: String): NodeStrategyVerdict {
        if (ns == null) return empty(wid)
        val item = ns.getAsJsonArray("items")?.firstOrNull { el: JsonElement ->
            el.isJsonObject && el.asJsonObject.s("wid") == wid
        }?.asJsonObject ?: return empty(wid)

        val p = item.getAsJsonObject("primary") ?: return empty(wid)
        val style = p.s("style")
        val index = p.s("index")
        val grade = p.s("grade").ifEmpty { "WEAK" }
        val inEx = p.d("inExcess")
        val outEx = p.d("outExcess")
        val outWin = p.d("outWin")
        val outP = p.dn("outP")
        val dropBestP = p.dn("dropBestP")
        val window = item.s("window")
        val caveat = ns.s("caveat")

        val headline = when (grade) {
            "STRONG" -> "节点前建仓：偏向【$style · $index】"
            "MODERATE" -> "节点前可关注：【$style · $index】"
            else -> "节点前仅观察：【$style · $index】（证据偏弱）"
        }

        val evidence = when (grade) {
            "STRONG" -> "样本外稳健(经去极值检验) · 超额 ${fmtPct(outEx)} · 胜率 ${outWin.toInt()}%" +
                (outP?.let { " · p=${String.format("%.3f", it)}" } ?: "") +
                (dropBestP?.let { " · 去最好一年后 p=${String.format("%.3f", it)}" } ?: "")
            "MODERATE" -> "弱稳健参考(${if (outP != null && outP < 0.05) "压线显著但去极值失效" else "超额为正"}) · 样本外超额 ${fmtPct(outEx)} · 胜率 ${outWin.toInt()}%" +
                (dropBestP?.let { " · 去最好一年后 p=${String.format("%.3f", it)}" } ?: "")
            else -> "样本内强/样本外衰减 · 样本外超额 ${fmtPct(outEx)}"
        }

        val note = when (grade) {
            "STRONG" -> "该板块在样本外（2016 后）仍保持正向超额，是本节点最可靠的建仓方向；但季节效应整体在弱化，仍需结合当期量能与政策验证，非确定性规律。"
            "MODERATE" -> "样本外超额为正但统计显著性有限，仅作为提高胜率的参考，建议小仓位试探并严格止损。"
            else -> "样本内表现亮眼，但样本外明显衰减甚至反转，属典型过拟合信号；仅作观察，请勿据此重仓。$caveat"
        }.let { if (grade == "WEAK" && !it.contains("非确定性")) "$it 非确定性。" else it }

        val alts = item.getAsJsonArray("alts")?.map { a ->
            val ao = a.asJsonObject
            "${ao.s("style")}·${ao.s("index")}"
        } ?: emptyList()

        return NodeStrategyVerdict(
            wid = wid, style = style, index = index, window = window,
            headline = headline, evidence = evidence, note = note, grade = grade,
            inExcess = inEx, outExcess = outEx, outWin = outWin, outP = outP,
            dropBestP = dropBestP, alts = alts,
        )
    }

    private fun empty(wid: String) = NodeStrategyVerdict(
        wid = wid, style = "", index = "", window = "", headline = "",
        evidence = "", note = "", grade = "", inExcess = 0.0,
        outExcess = 0.0, outWin = 0.0, outP = null,
    )

    private fun fmtPct(v: Double): String = String.format("%+.2f%%", v)
}
