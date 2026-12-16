package com.workbuddy.ashare.monitor.feature.system

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.workbuddy.ashare.monitor.core.model.DeviceInfo
import com.workbuddy.ashare.monitor.core.model.NetworkStatus
import com.workbuddy.ashare.monitor.core.model.UpdateInfo
import com.workbuddy.ashare.monitor.di.ServiceLocator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class SystemUiState(
    val device: DeviceInfo? = null,
    val network: NetworkStatus? = null,
    val update: UpdateInfo? = null,
    val serverUrl: String = "",
    val checking: Boolean = false,
    val pushEnabled: Boolean = true,
    val refreshMs: String = "",
    val message: String? = null
)

class SystemViewModel : ViewModel() {
    private val ota = ServiceLocator.otaManager()
    private val _ui = MutableStateFlow(SystemUiState())
    val ui: StateFlow<SystemUiState> = _ui

    fun load() {
        _ui.value = _ui.value.copy(
            device = ota.deviceInfo(),
            network = ota.networkStatus(),
            serverUrl = ota.serverUrl(),
            pushEnabled = ServiceLocator.otaPushManager().enabled(),
            refreshMs = ServiceLocator.prefs().autoRefreshMs().toString()
        )
    }

    fun onRefreshInput(v: String) { _ui.value = _ui.value.copy(refreshMs = v) }

    /** 保存自动刷新间隔。返回是否触发了软下限裁剪（用于 UI 提示）。 */
    fun saveRefreshMs(): Boolean {
        val input = _ui.value.refreshMs.toLongOrNull() ?: ServiceLocator.prefs().autoRefreshMs()
        val effective = ServiceLocator.prefs().saveAutoRefreshMs(input)
        val clamped = input < com.workbuddy.ashare.monitor.core.storage.AppPrefs.AUTO_REFRESH_MIN_MS
        _ui.value = _ui.value.copy(
            refreshMs = effective.toString(),
            message = if (clamped)
                "已按交易所行情最小更新粒度调整为 ${effective}ms（更短无新数据且会被限流）"
            else "自动刷新间隔已设为 ${effective}ms"
        )
        return clamped
    }

    fun togglePush() {
        val next = !_ui.value.pushEnabled
        ServiceLocator.otaPushManager().setEnabled(next)
        _ui.value = _ui.value.copy(
            pushEnabled = next,
            message = if (next) "实时推送已开启" else "实时推送已关闭（保留定时检查）"
        )
    }

    fun saveServer(url: String) {
        ota.saveServerUrl(url)
        // 地址变更后重启长连接，立即指向新服务器
        ServiceLocator.otaPushManager().stop()
        ServiceLocator.otaPushManager().start()
        _ui.value = _ui.value.copy(serverUrl = ota.serverUrl(), message = "服务器地址已保存并重连")
    }

    fun onServerInput(url: String) {
        _ui.value = _ui.value.copy(serverUrl = url)
    }

    fun checkUpdate() {
        _ui.value = _ui.value.copy(checking = true, message = null)
        viewModelScope.launch {
            ota.checkUpdate()
                .onSuccess { info ->
                    _ui.value = _ui.value.copy(checking = false, update = info,
                        message = if (info.hasApkUpdate) "发现新版本 ${info.serverApkCode}" else "当前已是最新版本")
                }
                .onFailure { _ui.value = _ui.value.copy(checking = false, message = "检查失败：${it.message}") }
        }
    }

    fun consumeMessage() { _ui.value = _ui.value.copy(message = null) }
}
