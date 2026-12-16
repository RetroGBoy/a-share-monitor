package com.workbuddy.ashare.monitor.feature.scenario

import androidx.lifecycle.ViewModel
import com.workbuddy.ashare.monitor.core.data.StaticRepo
import com.workbuddy.ashare.monitor.core.data.objOf
import com.workbuddy.ashare.monitor.core.storage.AppPrefs
import com.workbuddy.ashare.monitor.domain.calc.ScenarioEval
import com.workbuddy.ashare.monitor.domain.calc.evalScenarios
import java.util.Calendar

/** 情境预警状态：数据指纹输入 + 实时评估。 */
data class ScenarioState(
    val metrics: Map<String, Any> = emptyMap(),
    val results: List<ScenarioEval> = emptyList(),
    val filter: String = "all"
)

class ScenarioViewModel(private val prefs: AppPrefs) : ViewModel() {
    var state = androidx.compose.runtime.mutableStateOf(ScenarioState())
        private set

    private val lib = StaticRepo.arr("scenarioLib")
    private val monthStats = StaticRepo.obj("backtest").objOf("monthStats")

    init {
        val saved = prefs.getObj<HashMap<String, Any>>(KEY_METRICS) ?: HashMap()
        recompute(saved)
    }

    private fun recompute(metrics: Map<String, Any>) {
        val now = Calendar.getInstance()
        val ev = evalScenarios(now.get(Calendar.MONTH) + 1, metrics, lib, monthStats)
        state.value = state.value.copy(metrics = metrics, results = ev)
    }

    fun setMetric(k: String, value: Any?) {
        val m = HashMap(state.value.metrics)
        if (value == null) m.remove(k) else m[k] = value
        recompute(m)
    }

    fun save() { prefs.put(KEY_METRICS, HashMap(state.value.metrics)) }

    fun clear() { prefs.remove(KEY_METRICS); recompute(emptyMap()) }

    fun setFilter(f: String) { state.value = state.value.copy(filter = f) }

    companion object { const val KEY_METRICS = "scenario_metrics" }
}
