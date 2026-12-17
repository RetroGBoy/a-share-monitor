package com.workbuddy.ashare.monitor.feature.alert

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.workbuddy.ashare.monitor.core.model.MarketSnapshot
import com.workbuddy.ashare.monitor.core.storage.AppPrefs
import com.workbuddy.ashare.monitor.core.util.PollGuard
import com.workbuddy.ashare.monitor.data.repository.MarketRepository
import com.workbuddy.ashare.monitor.di.ServiceLocator
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlin.system.measureTimeMillis

/** 预警看板状态。 */
data class AlertUiState(
    val snapshot: MarketSnapshot? = null,
    val loading: Boolean = false,
    val autoRefreshMs: Long = AppPrefs.AUTO_REFRESH_DEFAULT_MS,
    val autoRunning: Boolean = false,
    val lastAutoAt: String = "",
    val message: String? = null
)

class AlertViewModel : ViewModel() {
    private val repo: MarketRepository = ServiceLocator.marketRepository()
    private val prefs: AppPrefs = ServiceLocator.prefs()
    private val _ui = MutableStateFlow(
        AlertUiState(snapshot = repo.loadSnapshot(), autoRefreshMs = prefs.autoRefreshMs())
    )
    val ui: StateFlow<AlertUiState> = _ui
    private var pollJob: Job? = null
    private val refreshMutex = Mutex()

    /** 核心刷新：从交易所一手源抓指数并落快照。silent=true 时不改 loading 文案。 */
    fun refresh(silent: Boolean = false) {
        if (!silent) _ui.value = _ui.value.copy(loading = true, message = null)
        viewModelScope.launch { doRefresh(silent) }
    }

    /**
     * 实际刷新，返回本次耗时（ms）。用 Mutex 串行化，杜绝手动/自动并发叠加。
     * tryLock 失败说明上一次刷新仍在进行，直接跳过本次（丢弃重叠请求）。
     */
    private suspend fun doRefresh(silent: Boolean): Long {
        if (!refreshMutex.tryLock()) return 0L
        try {
            return measureTimeMillis {
                repo.refreshIndices()
                    .onSuccess {
                        _ui.value = _ui.value.copy(
                            snapshot = it, loading = false,
                            autoRunning = _ui.value.autoRunning,
                            lastAutoAt = com.workbuddy.ashare.monitor.core.util.Format.nowStamp(),
                            message = if (silent) null else "已从交易所一手源刷新 ${it.indices.size} 项指数"
                        )
                    }
                    .onFailure {
                        _ui.value = _ui.value.copy(
                            loading = false,
                            message = if (silent) null else "刷新失败：${it.message ?: "未知错误"}"
                        )
                    }
            }
        } finally {
            refreshMutex.unlock()
        }
    }

    /**
     * 启动前台自动刷新循环：进入即刻刷新一次，此后每 interval 毫秒刷新。
     * 由界面在 Lifecycle ON_RESUME 时调用，ON_PAUSE 时调用 stopAutoRefresh，避免后台耗电。
     */
    fun startAutoRefresh() {
        if (pollJob?.isActive == true) return
        _ui.value = _ui.value.copy(autoRunning = true)
        val configured = PollGuard.clampInterval(prefs.autoRefreshMs())
        pollJob = viewModelScope.launch {
            // 打开即刷一次，并等待完成；此后每轮都 await 完成再按实测耗时决定下次间隔，
            // 从根上杜绝"请求叠加"。见 PollGuard.nextDelay。
            var lastCost = withContext(kotlinx.coroutines.Dispatchers.Default) { doRefresh(silent = true) }
            while (isActive) {
                delay(PollGuard.nextDelay(configured, lastCost))
                if (!isActive) break
                lastCost = withContext(kotlinx.coroutines.Dispatchers.Default) { doRefresh(silent = true) }
            }
        }
    }

    fun stopAutoRefresh() {
        pollJob?.cancel()
        pollJob = null
        _ui.value = _ui.value.copy(autoRunning = false)
    }

    /** 更新自动刷新间隔（毫秒）。返回实际生效值（含软下限），并立即按新间隔重启循环。 */
    fun setAutoRefreshMs(ms: Long): Long {
        val effective = prefs.saveAutoRefreshMs(ms)
        val wasRunning = _ui.value.autoRunning
        if (wasRunning) stopAutoRefresh()
        _ui.value = _ui.value.copy(autoRefreshMs = effective)
        if (wasRunning) startAutoRefresh()
        return effective
    }

    fun consumeMessage() { _ui.value = _ui.value.copy(message = null) }
}
