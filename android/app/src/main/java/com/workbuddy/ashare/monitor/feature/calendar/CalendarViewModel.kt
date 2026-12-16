package com.workbuddy.ashare.monitor.feature.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.workbuddy.ashare.monitor.core.model.IndexQuote
import com.workbuddy.ashare.monitor.data.repository.INDEX_CODES
import com.workbuddy.ashare.monitor.di.ServiceLocator
import com.workbuddy.ashare.monitor.domain.analysis.AuthorityNode
import com.workbuddy.ashare.monitor.domain.analysis.NodeCategory
import com.workbuddy.ashare.monitor.domain.analysis.buildAuthorityCalendar
import com.workbuddy.ashare.monitor.domain.analysis.upcomingNodes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.Calendar

data class CalendarUiState(
    val allNodes: List<AuthorityNode> = emptyList(),
    val upcoming: List<AuthorityNode> = emptyList(),
    val filter: NodeCategory? = null,
    val market: List<IndexQuote> = emptyList(),
    val asOf: String = ""
)

/** 财经日历后台：权威节点推算 + 一手指数快照（实时动态）。 */
class CalendarViewModel : ViewModel() {
    private val marketRepo = ServiceLocator.marketRepository()
    private val _ui = MutableStateFlow(CalendarUiState())
    val ui: StateFlow<CalendarUiState> = _ui

    init {
        val now = Calendar.getInstance()
        val nodes = buildAuthorityCalendar(now.get(Calendar.YEAR))
        _ui.value = _ui.value.copy(
            allNodes = nodes,
            upcoming = upcomingNodes(nodes, now.get(Calendar.MONTH) + 1)
        )
        refreshMarket()
    }

    fun setFilter(cat: NodeCategory?) {
        _ui.value = _ui.value.copy(filter = cat)
    }

    fun visibleNodes(): List<AuthorityNode> {
        val f = _ui.value.filter
        return if (f == null) _ui.value.allNodes else _ui.value.allNodes.filter { it.category == f }
    }

    fun refreshMarket() {
        viewModelScope.launch {
            marketRepo.refreshIndices().onSuccess { snap ->
                _ui.value = _ui.value.copy(market = snap.indices, asOf = snap.asOf)
            }
        }
    }
}
