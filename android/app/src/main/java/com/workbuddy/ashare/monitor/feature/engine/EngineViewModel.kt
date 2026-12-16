package com.workbuddy.ashare.monitor.feature.engine

import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import com.workbuddy.ashare.monitor.core.data.StaticRepo
import com.workbuddy.ashare.monitor.core.data.str
import com.workbuddy.ashare.monitor.domain.analysis.boardsByCycle
import com.workbuddy.ashare.monitor.domain.analysis.screenCoreStocks
import com.workbuddy.ashare.monitor.domain.analysis.screenChains
import com.workbuddy.ashare.monitor.domain.calc.SectorRank
import com.workbuddy.ashare.monitor.domain.calc.rankSectors

/** 分析引擎状态：板块权重（可调）、框选集合、排序结果、周期产业/核心标的/产业链筛选。 */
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

    // ===== 周期 × 产业板块 × 核心标的 =====
    var cycleType = mutableStateOf("全部")
        private set
    var cycleBoards = mutableStateOf(boardsByCycle("全部"))
        private set
    var corePosition = mutableStateOf("全部")
        private set
    var coreKeyword = mutableStateOf("")
        private set
    var coreStocks = mutableStateOf(screenCoreStocks())
        private set

    // ===== 产业链关键环节（从持仓体检迁移至此） =====
    var chainLens = mutableStateOf("全部")
        private set
    var chainKeyword = mutableStateOf("")
        private set
    var chainResults = mutableStateOf(screenChains("全部"))
        private set

    fun setWeight(k: String, v: Int) { weights[k] = v; refresh() }
    fun applyPreset(w: Map<String, Int>) { weights.clear(); weights.putAll(w); refresh() }
    fun togglePick(name: String) { if (!picked.add(name)) picked.remove(name); refresh() }
    fun pickTop5() { picked.clear(); picked.addAll(ranks.value.take(5).map { it.name }); refresh() }
    fun clearPick() { picked.clear(); refresh() }
    fun setBankChain(k: String) { bankChainKey.value = k }

    fun setCycleType(t: String) { cycleType.value = t; cycleBoards.value = boardsByCycle(t) }
    fun setCorePosition(p: String) { corePosition.value = p; coreStocks.value = screenCoreStocks(p, coreKeyword.value) }
    fun setCoreKeyword(k: String) { coreKeyword.value = k; coreStocks.value = screenCoreStocks(corePosition.value, k) }

    fun setChainLens(l: String) { chainLens.value = l; chainResults.value = screenChains(l, chainKeyword.value) }
    fun setChainKeyword(k: String) { chainKeyword.value = k; chainResults.value = screenChains(chainLens.value, k) }

    private fun refresh() { ranks.value = rank() }

    private fun rank(): List<SectorRank> =
        rankSectors(StaticRepo.arr("sectors"), factorKeys, weights)
}
