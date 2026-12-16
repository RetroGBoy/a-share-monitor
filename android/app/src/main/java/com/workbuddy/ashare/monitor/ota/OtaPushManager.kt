package com.workbuddy.ashare.monitor.ota

import android.content.Context
import android.content.Intent
import android.util.Log
import com.workbuddy.ashare.monitor.MainActivity
import com.workbuddy.ashare.monitor.core.storage.AppPrefs
import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * 推送级实时 OTA 核心：
 *   - 与 OTA 服务端建立 WebSocket 长连接
 *   - 服务端 POST /api/publish 发布新版本时，主动推送 update 消息
 *   - 客户端收到后校验 sequence（去重），自动下载 APK + MD5 校验，弹出通知引导安装
 *   - 断线指数退避重连；网络不可用/未开启推送时优雅降级为“启动检查 + WorkManager 轮询”
 *
 * 真实边界：Android 禁止第三方静默安装，最终安装需用户点击确认（系统签名/root 除外）。
 */
class OtaPushManager(
    private val ctx: Context,
    private val prefs: AppPrefs
) {
    private val gson = Gson()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS) // 长连接不设读超时
        .pingInterval(30, TimeUnit.SECONDS)     // 心跳保活
        .build()

    @Volatile private var ws: WebSocket? = null
    @Volatile private var running = false
    private var reconnectJob: Job? = null

    fun enabled(): Boolean = prefs.getString(AppPrefs.KEY_PUSH_ENABLED, "1") == "1"

    fun setEnabled(on: Boolean) {
        prefs.putString(AppPrefs.KEY_PUSH_ENABLED, if (on) "1" else "0")
        if (on) start() else stop()
    }

    fun start() {
        if (!enabled()) return
        if (running) return
        // GitHub 源没有 WebSocket 推送服务，跳过长连接；升级检查走启动/定时拉取 manifest。
        if (OtaManager.isGitHubSource(prefs.getString(AppPrefs.KEY_SERVER_URL, OtaManager.DEFAULT_SERVER))) {
            Log.d(TAG, "当前为 GitHub 更新源，实时推送不可用，依赖启动/定时检查")
            return
        }
        running = true
        OtaNotifier.ensureChannel(ctx)
        connect()
    }

    fun stop() {
        running = false
        reconnectJob?.cancel()
        ws?.cancel()
        ws = null
    }

    private fun wsUrl(): String {
        val base = prefs.getString(AppPrefs.KEY_SERVER_URL, OtaManager.DEFAULT_SERVER)
        return OtaProtocol.toWsUrl(base)
    }

    private fun connect() {
        if (!running) return
        val req = Request.Builder().url(wsUrl()).build()
        ws = client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                Log.d(TAG, "WS 已连接: ${wsUrl()}")
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleMessage(text)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.w(TAG, "WS 连接失败: ${t.message}")
                scheduleReconnect()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                scheduleReconnect()
            }
        })
    }

    private fun scheduleReconnect() {
        if (!running) return
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            var backoff = 3L
            while (isActive && running) {
                delay(backoff)
                if (!running) return@launch
                Log.d(TAG, "WS 重连尝试，${backoff}s 后")
                connect()
                backoff = (backoff * 2).coerceAtMost(300) // 指数退避封顶 5 分钟
                // connect 成功会保持；失败会再次进入此逻辑，简单起见每次退避递增
                delay(1000)
                if (ws != null) break
            }
        }
    }

    private fun handleMessage(text: String) {
        val msg = try { gson.fromJson(text, JsonObject::class.java) } catch (e: Exception) {
            Log.w(TAG, "非法推送消息"); return
        }
        when (msg.get("type")?.asString) {
            "update" -> {
                val seq = msg.get("sequence")?.asLong ?: 0L
                val last = prefs.getString(AppPrefs.KEY_LAST_SEQUENCE, "0").toLongOrNull() ?: 0L
                val code = msg.get("apkCode")?.asInt ?: 0
                val current = try {
                    ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionCode
                } catch (e: Exception) { 0 }
                if (!OtaProtocol.shouldUpdate(code, current, seq, last)) {
                    Log.d(TAG, "忽略推送: seq=$seq<=last=$last 或 code=$code<=current=$current")
                    return
                }
                val version = msg.get("apkVersion")?.asString ?: ""
                val url = msg.get("apkUrl")?.asString ?: ""
                val md5 = msg.get("apkMd5")?.asString ?: ""
                val changelog = msg.getAsJsonArray("changelog")?.map { it.asString } ?: emptyList()
                prefs.putString(AppPrefs.KEY_LAST_SEQUENCE, seq.toString())
                onNewVersion(code, version, url, md5, changelog)
            }
            "hello" -> {
                // 连接建立后的版本快照：也做一次静默检查，避免错过推送期间发布的版本
                val code = msg.get("apkCode")?.asInt ?: 0
                val current = try {
                    ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionCode
                } catch (e: Exception) { 0 }
                if (code > current) {
                    scope.launch {
                        val info = com.workbuddy.ashare.monitor.di.ServiceLocator.otaManager().checkUpdate()
                        info.getOrNull()?.let {
                            val mf = it.manifest
                            onNewVersion(
                                code,
                                mf["apkVersion"]?.toString() ?: "",
                                mf["apkUrl"]?.toString() ?: "",
                                mf["apkMd5"]?.toString() ?: "",
                                (mf["changelog"] as? List<*>)?.map { c -> c.toString() } ?: emptyList()
                            )
                        }
                    }
                }
            }
        }
    }

    private fun onNewVersion(code: Int, version: String, url: String, md5: String, changelog: List<String>) {
        if (url.isBlank()) {
            OtaNotifier.show(ctx, "发现新版本 $version", "下载链接未配置，请在系统中心手动设置服务器。", openIntent())
            return
        }
        scope.launch {
            val ota = com.workbuddy.ashare.monitor.di.ServiceLocator.otaManager()
            val result = ota.downloadApk(url, version, md5.ifBlank { null })
            result.onSuccess { apk: File ->
                val text = buildString {
                    append("新版本 $version (code=$code) 已下载完成。\n")
                    if (changelog.isNotEmpty()) append(changelog.joinToString("\n") { "· $it" })
                    append("\n点击安装（Android 需确认安装）。")
                }
                OtaNotifier.show(ctx, "新版本已就绪", text, ota.installIntent(apk))
                Log.d(TAG, "APK 下载并校验通过: ${apk.absolutePath}")
            }.onFailure { e ->
                OtaNotifier.show(ctx, "新版本下载失败", "${e.message}\n将在下次检查时重试。", openIntent())
                Log.w(TAG, "下载失败: ${e.message}")
            }
        }
    }

    private fun openIntent(): Intent =
        Intent(ctx, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    companion object {
        private const val TAG = "OtaPush"
    }
}
