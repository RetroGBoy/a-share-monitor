package com.workbuddy.ashare.monitor.feature.system

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.workbuddy.ashare.monitor.core.model.DeviceInfo
import com.workbuddy.ashare.monitor.core.model.NetworkStatus
import com.workbuddy.ashare.monitor.core.model.UpdateInfo
import com.workbuddy.ashare.monitor.di.ServiceLocator
import com.workbuddy.ashare.monitor.ota.OtaProtocol
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class SystemUiState(
    val device: DeviceInfo? = null,
    val network: NetworkStatus? = null,
    val update: UpdateInfo? = null,
    val serverUrl: String = "",
    val checking: Boolean = false,
    val pushEnabled: Boolean = true,
    val contentPushEnabled: Boolean = true,
    val contrarianEnabled: Boolean = true,
    val refreshMs: String = "",
    val downloading: Boolean = false,
    val downloadProgress: Int = 0,
    val downloadedApk: File? = null,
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
            contentPushEnabled = ServiceLocator.prefs().contentPushEnabled(),
            contrarianEnabled = ServiceLocator.prefs().contrarianEnabled(),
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

    /** 内容重要性分级推送开关：仅 P0/P1 重大内容打断用户。 */
    fun toggleContentPush() {
        val next = !_ui.value.contentPushEnabled
        ServiceLocator.prefs().saveContentPushEnabled(next)
        _ui.value = _ui.value.copy(
            contentPushEnabled = next,
            message = if (next) "重大内容提醒已开启（仅持仓相关 P0/P1）" else "重大内容提醒已关闭"
        )
    }

    /** 反常识信号开关：利好兑现风险 / 利空出尽机会的概率提示（非确定性）。 */
    fun toggleContrarian() {
        val next = !_ui.value.contrarianEnabled
        ServiceLocator.prefs().saveContrarianEnabled(next)
        _ui.value = _ui.value.copy(
            contrarianEnabled = next,
            message = if (next) "反常识信号提示已开启（概率参考，非确定性）" else "反常识信号提示已关闭"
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

    /** 下载最新版本 APK 并拉起安装。发现新版本后由「下载并安装」按钮触发。 */
    fun downloadAndInstall() {
        val info = _ui.value.update ?: return
        if (!info.hasApkUpdate) {
            _ui.value = _ui.value.copy(message = "当前已是最新版本，无需下载")
            return
        }
        val apk = OtaProtocol.apkInfo(info.manifest)
        if (!apk.downloadable) {
            _ui.value = _ui.value.copy(message = "升级清单缺少有效的 APK 下载地址，请检查 manifest.json")
            return
        }
        _ui.value = _ui.value.copy(downloading = true, downloadProgress = 0, message = "正在下载 ${apk.version}…")
        viewModelScope.launch {
            ota.downloadApk(apk.url, apk.version, apk.md5) { pct ->
                // 下载在 IO 线程回调，切回主线程更新 UI
                viewModelScope.launch(Dispatchers.Main) {
                    _ui.value = _ui.value.copy(downloadProgress = pct)
                }
            }.onSuccess { file ->
                _ui.value = _ui.value.copy(downloading = false, downloadProgress = 100, downloadedApk = file)
                if (!ota.canInstallApk()) {
                    // 未授予「安装未知应用」权限：拉起系统设置页让用户体验一次授权
                    ota.openInstallSettings()
                    _ui.value = _ui.value.copy(message = "下载完成，请先允许本应用安装未知应用，再点「安装」")
                    return@onSuccess
                }
                installDownloaded()
            }.onFailure { e ->
                _ui.value = _ui.value.copy(downloading = false, downloadProgress = 0,
                    message = "下载失败：${e.message}")
            }
        }
    }

    /** 授权后 / 下载完成后，用已下载并校验过的 APK 拉起安装。 */
    fun installDownloaded() {
        val file = _ui.value.downloadedApk
        if (file == null || !file.exists()) {
            _ui.value = _ui.value.copy(message = "尚无已下载的安装包，请先「下载更新」")
            return
        }
        if (!ota.canInstallApk()) {
            ota.openInstallSettings()
            _ui.value = _ui.value.copy(message = "请先允许本应用安装未知应用，再点「安装」")
            return
        }
        ota.installApk(file)
        _ui.value = _ui.value.copy(message = "已拉起安装，请按系统提示完成")
    }

    fun consumeMessage() { _ui.value = _ui.value.copy(message = null) }
}
