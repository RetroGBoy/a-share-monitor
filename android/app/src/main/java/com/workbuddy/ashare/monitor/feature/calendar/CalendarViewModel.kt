package com.workbuddy.ashare.monitor.feature.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.workbuddy.ashare.monitor.core.model.FeedItem
import com.workbuddy.ashare.monitor.core.model.IndexQuote
import com.workbuddy.ashare.monitor.data.repository.INDEX_CODES
import com.workbuddy.ashare.monitor.di.ServiceLocator
import com.workbuddy.ashare.monitor.feature.alert.ContentPushDispatcher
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
    val asOf: String = "",
    // 实时资讯流（新闻/政策动态刷新）
    val news: List<FeedItem> = emptyList(),
    val newsLoading: Boolean = false,
    val newsAsOf: String = ""
)

/** 财经日历后台：权威节点推算 + 一手指数快照（实时动态）。 */
class CalendarViewModel : ViewModel() {
    private val marketRepo = ServiceLocator.marketRepository()
    private val feedRepo = ServiceLocator.feedRepository()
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
        refreshNews()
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

    /** 实时刷新新闻/政策资讯（新浪滚动 + 巨潮一手公告）。 */
    fun refreshNews() {
        _ui.value = _ui.value.copy(newsLoading = true)
        viewModelScope.launch {
            feedRepo.refresh()
                .onSuccess { list ->
                    _ui.value = _ui.value.copy(news = list, newsLoading = false,
                        newsAsOf = com.workbuddy.ashare.monitor.core.util.Format.nowStamp())
                    // 内容重要性分级推送：仅 P0/P1 打断用户，反常识信号按配置改写文案。
                    // 推送失败绝不影响资讯展示（通知权限未授予时静默跳过）。
                    runCatching {
                        ContentPushDispatcher.dispatch(
                            ServiceLocator.applicationContext(), ServiceLocator.prefs(), list
                        )
                    }
                }
                .onFailure {
                    _ui.value = _ui.value.copy(news = feedRepo.cached(), newsLoading = false)
                }
        }
    }
}
