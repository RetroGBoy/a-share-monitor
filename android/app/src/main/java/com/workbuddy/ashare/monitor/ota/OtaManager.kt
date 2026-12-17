package com.workbuddy.ashare.monitor.ota

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.google.gson.Gson
import com.workbuddy.ashare.monitor.core.model.DeviceInfo
import com.workbuddy.ashare.monitor.core.model.NetworkStatus
import com.workbuddy.ashare.monitor.core.model.UpdateInfo
import com.workbuddy.ashare.monitor.core.storage.AppPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * 原生 OTA + 设备识别 + 网络状态服务（不依赖 Capacitor 桥接）。
 * 所有网络/文件操作在 IO 线程，结果回主线程由调用方处理。
 */
class OtaManager(private val ctx: Context, private val prefs: AppPrefs) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS).readTimeout(120, TimeUnit.SECONDS).build()
    private val gson = Gson()

    companion object {
        /** 默认从 GitHub raw 拉取 manifest（在线升级走 GitHub Releases）。 */
        const val DEFAULT_SERVER = "https://raw.githubusercontent.com/RetroGBoy/a-share-monitor/main/ota-server"
        const val GITHUB_HOST = "raw.githubusercontent.com"

        /** 是否为 GitHub raw 源（GitHub 无 WebSocket 推送服务，此时跳过 WS 长连接）。 */
        fun isGitHubSource(url: String): Boolean = url.contains(GITHUB_HOST, ignoreCase = true)
    }

    fun serverUrl(): String {
        val u = prefs.getString(AppPrefs.KEY_SERVER_URL, DEFAULT_SERVER)
        return u.trim().trimEnd('/')
    }

    fun saveServerUrl(url: String) {
        prefs.putString(AppPrefs.KEY_SERVER_URL, url.trim().trimEnd('/'))
    }

    // ===== 设备识别 =====
    fun deviceInfo(): DeviceInfo {
        val installId = prefs.getString("install_id").ifEmpty {
            UUID.randomUUID().toString().also { prefs.putString("install_id", it) }
        }
        val androidId = try {
            Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ANDROID_ID) ?: ""
        } catch (e: Exception) { "" }
        val pi = appInfo()
        val raw = "$androidId|${Build.MODEL}|${Build.BRAND}|$installId"
        return DeviceInfo(
            installId = installId,
            deviceId = shortMd5(raw),
            model = Build.MODEL, brand = Build.BRAND, manufacturer = Build.MANUFACTURER,
            osVersion = Build.VERSION.RELEASE, sdk = Build.VERSION.SDK_INT,
            abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "",
            locale = Locale.getDefault().toString(), timezone = TimeZone.getDefault().id ?: "",
            emulator = isEmulator(), appVersion = pi.versionName ?: "", appCode = pi.versionCode,
            packageName = ctx.packageName
        )
    }

    // ===== 网络状态 =====
    fun networkStatus(): NetworkStatus {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return NetworkStatus()
        val active = cm.activeNetwork
        val nc = active?.let { cm.getNetworkCapabilities(it) }
        val connected = nc?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val validated = nc?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        val type = when {
            nc?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> "wifi"
            nc?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "cellular"
            nc?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true -> "ethernet"
            nc?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true -> "vpn"
            else -> "none"
        }
        val operator = try {
            ((ctx.getSystemService(Context.TELEPHONY_SERVICE) as? android.telephony.TelephonyManager)?.networkOperatorName ?: "")
        } catch (e: Exception) { "" }
        return NetworkStatus(
            connected = connected, validated = validated, type = type,
            metered = nc?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == false,
            bandwidthKbps = nc?.linkDownstreamBandwidthKbps ?: 0,
            operator = operator
        )
    }

    // ===== 检查更新 =====
    suspend fun checkUpdate(): Result<UpdateInfo> = withContext(Dispatchers.IO) {
        runCatching {
            // 带时间戳破 raw 的 CDN 缓存，确保发布后立即可见新版本
            val json = httpGet(OtaProtocol.manifestUrl(serverUrl(), System.currentTimeMillis()))
            val map: Map<String, Any> = gson.fromJson(json, Map::class.java) as Map<String, Any>
            val serverCode = (map["apkCode"] as? Number)?.toInt() ?: 0
            val current = appInfo().versionCode
            UpdateInfo(
                hasApkUpdate = serverCode > current,
                currentApkCode = current, serverApkCode = serverCode,
                server = serverUrl(), manifest = map
            )
        }
    }

    // ===== 下载 APK 并校验 =====
    /** @param onProgress 下载进度百分比回调（0-100），在 IO 线程回调，UI 层需切主线程。 */
    suspend fun downloadApk(url: String, version: String, md5: String?, onProgress: ((Int) -> Unit)? = null): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(ctx.cacheDir, "ota/apk").apply { if (!exists()) mkdirs() }
            val apk = File(dir, "update-${version.ifEmpty { "new" }}.apk")
            downloadToFile(url, apk, onProgress)
            if (!md5.isNullOrEmpty()) {
                val actual = md5Of(apk)
                if (!md5.equals(actual, ignoreCase = true)) {
                    apk.delete()
                    throw IllegalStateException("APK 校验失败：期望 $md5 实际 $actual")
                }
            }
            apk
        }
    }

    fun canInstallApk(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ctx.packageManager.canRequestPackageInstalls()

    private fun installIntentFor(apk: File): Intent {
        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N)
            FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", apk)
        else Uri.fromFile(apk)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun installApk(apk: File) {
        ctx.startActivity(installIntentFor(apk))
    }

    /** 供通知栏 PendingIntent 使用的安装 Intent。 */
    fun installIntent(apk: File): Intent = installIntentFor(apk)

    fun openInstallSettings() {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = Uri.parse("package:${ctx.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(intent)
    }

    // ===== 工具 =====
    private fun appInfo(): PackageInfo =
        ctx.packageManager.getPackageInfo(ctx.packageName, 0)

    private fun isEmulator(): Boolean {
        val s = (Build.BRAND + Build.MODEL + Build.PRODUCT).lowercase(Locale.ROOT)
        return listOf("emulator", "generic", "sdk", "simulator").any { s.contains(it) }
    }

    private fun httpGet(url: String): String {
        val req = Request.Builder().url(url).build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw java.io.IOException("HTTP ${resp.code}")
            return resp.body?.string() ?: throw java.io.IOException("空响应")
        }
    }

    private fun downloadToFile(url: String, dest: File, onProgress: ((Int) -> Unit)? = null) {
        val req = Request.Builder().url(url).build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw java.io.IOException("HTTP ${resp.code}")
            val total = resp.body?.contentLength() ?: -1L
            var downloaded = 0L
            var lastPct = -1
            resp.body?.byteStream()?.use { input ->
                FileOutputStream(dest).use { out ->
                    val buf = ByteArray(8192)
                    var n = input.read(buf)
                    while (n > 0) {
                        out.write(buf, 0, n)
                        downloaded += n
                        if (onProgress != null && total > 0) {
                            val pct = ((downloaded * 100) / total).toInt().coerceIn(0, 100)
                            if (pct != lastPct) { lastPct = pct; onProgress(pct) }
                        }
                        n = input.read(buf)
                    }
                }
            } ?: throw java.io.IOException("空响应")
        }
    }

    private fun md5Of(file: File): String {
        val md = MessageDigest.getInstance("MD5")
        file.inputStream().use { input ->
            val buf = ByteArray(8192)
            var n = input.read(buf)
            while (n > 0) { md.update(buf, 0, n); n = input.read(buf) }
        }
        return md.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    private fun shortMd5(s: String): String =
        MessageDigest.getInstance("MD5").digest(s.toByteArray())
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }.take(16)
}
