package com.workbuddy.ashare.monitor.feature.engine

import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import com.workbuddy.ashare.monitor.core.data.StaticRepo
import com.workbuddy.ashare.monitor.core.data.intOf
import com.workbuddy.ashare.monitor.core.data.str
import com.workbuddy.ashare.monitor.domain.calc.SectorRank
import com.workbuddy.ashare.monitor.domain.calc.rankSectors

/** 分析引擎状态：板块权重（可调）、框选集合、排序结果。 */
class EngineViewModel : ViewModel() {
    val factorKeys = StaticRepo.arr("sectorFactors").map { it.asJsonObject.str("k") }
    var weights = mutableMapOf<String, Int>().apply {
        StaticRepo.obj("ENGINE_W").entrySet().forEach { put(it.key, it.value.asInt) }
    }
        private set
    var picked = mutableSetOf<String>()
        private set
    var ranks = mutableStateOf(rank())
        private set
    var bankChainKey = mutableStateOf(StaticRepo.arr("bankChains").firstOrNull()?.asJsonObject?.str("k") ?: "")
        private set

    fun setWeight(k: String, v: Int) { weights[k] = v; refresh() }
    fun applyPreset(w: Map<String, Int>) { weights.clear(); weights.putAll(w); refresh() }
    fun togglePick(name: String) { if (!picked.add(name)) picked.remove(name); refresh() }
    fun pickTop5() { picked.clear(); picked.addAll(ranks.value.take(5).map { it.name }); refresh() }
    fun clearPick() { picked.clear(); refresh() }
    fun setBankChain(k: String) { bankChainKey.value = k }

    private fun refresh() { ranks.value = rank() }

    private fun rank(): List<SectorRank> =
        rankSectors(StaticRepo.arr("sectors"), factorKeys, weights)
}
