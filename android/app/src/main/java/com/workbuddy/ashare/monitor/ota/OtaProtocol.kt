package com.workbuddy.ashare.monitor.ota

/** 从升级清单中提取的 APK 下载信息（纯数据，便于 JVM 单测）。 */
data class ApkInfo(val url: String, val version: String, val md5: String?) {
    /** 下载动作可执行的前提：必须是 http(s) 直链。 */
    val downloadable: Boolean get() = url.startsWith("http://") || url.startsWith("https://")
}

/** OTA 推送协议相关的纯函数，独立出来便于 JVM 单测。 */
object OtaProtocol {
    /** http(s) 服务器地址 -> ws(s) 长连接地址。 */
    fun toWsUrl(baseRaw: String): String {
        val base = baseRaw.trim().trimEnd('/')
        val wsBase = when {
            base.startsWith("https://") -> "wss://" + base.removePrefix("https://")
            base.startsWith("http://") -> "ws://" + base.removePrefix("http://")
            else -> base
        }
        return "$wsBase/ws"
    }

    /** 判断推送的版本是否比当前版本更新（去重 + 版本比较）。 */
    fun shouldUpdate(pushCode: Int, currentCode: Int, sequence: Long, lastSequence: Long): Boolean {
        if (sequence <= lastSequence) return false
        return pushCode > currentCode
    }

    /** 从 manifest.json 解析出的 Map 中提取 APK 下载信息，供「下载并安装」按钮使用。 */
    fun apkInfo(manifest: Map<*, *>?): ApkInfo {
        if (manifest == null) return ApkInfo("", "", null)
        fun s(key: String) = manifest[key]?.toString()?.trim().orEmpty()
        val url = s("apkUrl")
        val version = s("apkVersion").ifEmpty { s("version") }
        val md5 = s("apkMd5").ifEmpty { s("md5") }
        return ApkInfo(url, version, md5.ifEmpty { null })
    }

    /**
     * 拼 manifest 请求地址，并带时间戳参数破 CDN 缓存。
     * GitHub raw.githubusercontent.com 对 main 分支路径有边缘缓存，发布新版后旧 manifest 可能残留数分钟，
     * 导致用户收不到 OTA 提示。带唯一时间戳可强制回源，确保拿到最新清单。
     */
    fun manifestUrl(serverRaw: String, nowMillis: Long): String {
        val base = serverRaw.trim().trimEnd('/')
        val sep = if (base.contains("?")) "&" else "?"
        return "$base/manifest.json${sep}t=$nowMillis"
    }

    /** 下载进度百分比（0-100），避免除零。 */
    fun progressPercent(downloaded: Long, total: Long): Int =
        if (total <= 0) 0 else ((downloaded * 100) / total).toInt().coerceIn(0, 100)
}
