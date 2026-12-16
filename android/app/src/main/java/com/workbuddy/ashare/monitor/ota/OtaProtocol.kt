package com.workbuddy.ashare.monitor.ota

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
}
