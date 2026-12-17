package com.workbuddy.ashare.monitor.feature.policy

import androidx.lifecycle.ViewModel
import com.workbuddy.ashare.monitor.core.data.StaticRepo
import com.workbuddy.ashare.monitor.core.data.str
import com.workbuddy.ashare.monitor.core.data.strList
import com.workbuddy.ashare.monitor.domain.analysis.DecisionVerdict
import com.workbuddy.ashare.monitor.domain.analysis.decideText
import com.workbuddy.ashare.monitor.core.network.DynamicFeedApi

/** 政策归因状态：选中政策类型、输入政策/个股、生成确定方向研判。 */
data class PolicyState(
    val chosenKey: String = "monetary",
    val policyInput: String = "",
    val stockInput: String = "",
    val generated: Boolean = false,
    val verdict: DecisionVerdict? = null
)

class PolicyViewModel : ViewModel() {
    val steps = StaticRepo.arr("analysisSteps")
    val types = StaticRepo.arr("policyTypes")
    var state = androidx.compose.runtime.mutableStateOf(PolicyState())
        private set

    fun choose(k: String) {
        val name = types.firstOrNull { it.asJsonObject.str("key") == k }?.asJsonObject?.str("name") ?: ""
        state.value = state.value.copy(chosenKey = k, generated = false, verdict = null, policyInput = name)
    }
    fun setPolicy(v: String) { state.value = state.value.copy(policyInput = v, generated = false) }
    fun setStock(v: String) { state.value = state.value.copy(stockInput = v) }

    /** 生成确定性方向研判（信源核实+海内外+五维），不留中性/待核查。 */
    fun generate() {
        val p = currentType()
        val policy = state.value.policyInput.ifEmpty { p.str("name") }
        val enriched = buildString {
            append(policy).append(' ')
            append(p.strList("path").joinToString(" ")).append(' ')
            append(p.str("note"))
        }
        state.value = state.value.copy(generated = true,
            verdict = decideText(enriched, DynamicFeedApi.SOURCE_NEWS, "政策"))
    }

    fun currentType(): com.google.gson.JsonObject =
        types.firstOrNull { it.asJsonObject.str("key") == state.value.chosenKey }?.asJsonObject ?: types[0].asJsonObject
}
