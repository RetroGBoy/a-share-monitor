package com.workbuddy.ashare.monitor.feature.policy

import androidx.lifecycle.ViewModel
import com.workbuddy.ashare.monitor.core.data.StaticRepo
import com.workbuddy.ashare.monitor.core.data.str

/** 政策归因状态：选中政策类型、输入政策/个股、生成分析。 */
data class PolicyState(
    val chosenKey: String = "monetary",
    val policyInput: String = "",
    val stockInput: String = "",
    val generated: Boolean = false
)

class PolicyViewModel : ViewModel() {
    val steps = StaticRepo.arr("analysisSteps")
    val types = StaticRepo.arr("policyTypes")
    var state = androidx.compose.runtime.mutableStateOf(PolicyState())
        private set

    fun choose(k: String) { state.value = state.value.copy(chosenKey = k, generated = false) }
    fun setPolicy(v: String) { state.value = state.value.copy(policyInput = v) }
    fun setStock(v: String) { state.value = state.value.copy(stockInput = v) }
    fun generate() { state.value = state.value.copy(generated = true) }

    fun currentType(): com.google.gson.JsonObject =
        types.firstOrNull { it.asJsonObject.str("key") == state.value.chosenKey }?.asJsonObject ?: types[0].asJsonObject
}
