package com.workbuddy.ashare.monitor.feature.strategy

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.workbuddy.ashare.monitor.core.model.AdaptProfile
import com.workbuddy.ashare.monitor.core.model.StrategyIndicators
import com.workbuddy.ashare.monitor.core.model.StrategyResult
import com.workbuddy.ashare.monitor.core.storage.AppPrefs
import com.workbuddy.ashare.monitor.di.ServiceLocator
import com.workbuddy.ashare.monitor.domain.analysis.VolumeFundAnalysis
import com.workbuddy.ashare.monitor.domain.analysis.analyzeVolumeFund
import com.workbuddy.ashare.monitor.domain.strategy.AdaptResult
import com.workbuddy.ashare.monitor.domain.strategy.Adapter
import com.workbuddy.ashare.monitor.domain.usecase.GetStrategyUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class StrategyUiState(
    val result: StrategyResult? = null,
    val cached: StrategyIndicators? = null,
    val profile: AdaptProfile = AdaptProfile(),
    val adapted: AdaptResult? = null,
    val volumeFund: VolumeFundAnalysis? = null,
    val loading: Boolean = false,
    val message: String? = null
)

class StrategyViewModel : ViewModel() {
    private val useCase: GetStrategyUseCase = ServiceLocator.strategyUseCase()
    private val prefs: AppPrefs = ServiceLocator.prefs()
    private val _ui = MutableStateFlow(StrategyUiState(
        cached = useCase.cached(),
        profile = prefs.getObj<AdaptProfile>(AppPrefs.KEY_PROFILE) ?: AdaptProfile()
    ))
    val ui: StateFlow<StrategyUiState> = _ui

    init {
        // 进入即重算适配（用缓存或空态）
        if (_ui.value.result != null) recomputeAdapt()
        _ui.value.cached?.let { _ui.value = _ui.value.copy(volumeFund = analyzeVolumeFund(it)) }
    }

    fun refresh() {
        _ui.value = _ui.value.copy(loading = true, message = null)
        viewModelScope.launch {
            useCase()
                .onSuccess { r ->
                    _ui.value = _ui.value.copy(result = r, cached = r.indicators, loading = false,
                        volumeFund = analyzeVolumeFund(r.indicators),
                        message = "已按实时数据重新推断")
                    recomputeAdapt()
                }
                .onFailure { _ui.value = _ui.value.copy(loading = false, message = "推断失败：${it.message}") }
        }
    }

    fun updateProfile(transform: (AdaptProfile) -> AdaptProfile) {
        val p = transform(_ui.value.profile)
        prefs.put(AppPrefs.KEY_PROFILE, p)
        _ui.value = _ui.value.copy(profile = p)
        recomputeAdapt()
    }

    private fun recomputeAdapt() {
        val s = _ui.value.result ?: return
        _ui.value = _ui.value.copy(adapted = Adapter.adapt(s, _ui.value.profile))
    }

    fun consumeMessage() { _ui.value = _ui.value.copy(message = null) }
}
