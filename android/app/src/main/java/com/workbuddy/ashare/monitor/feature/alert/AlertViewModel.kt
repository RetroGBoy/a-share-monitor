package com.workbuddy.ashare.monitor.feature.alert

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.workbuddy.ashare.monitor.core.model.MarketSnapshot
import com.workbuddy.ashare.monitor.data.repository.MarketRepository
import com.workbuddy.ashare.monitor.di.ServiceLocator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** 预警看板状态。 */
data class AlertUiState(
    val snapshot: MarketSnapshot? = null,
    val loading: Boolean = false,
    val message: String? = null
)

class AlertViewModel : ViewModel() {
    private val repo: MarketRepository = ServiceLocator.marketRepository()
    private val _ui = MutableStateFlow(AlertUiState(snapshot = repo.loadSnapshot()))
    val ui: StateFlow<AlertUiState> = _ui

    fun refresh() {
        _ui.value = _ui.value.copy(loading = true, message = null)
        viewModelScope.launch {
            repo.refreshIndices()
                .onSuccess { _ui.value = AlertUiState(snapshot = it, message = "已从交易所一手源刷新 ${it.indices.size} 项指数") }
                .onFailure { _ui.value = _ui.value.copy(loading = false, message = "刷新失败：${it.message ?: "未知错误"}") }
        }
    }

    fun consumeMessage() { _ui.value = _ui.value.copy(message = null) }
}
