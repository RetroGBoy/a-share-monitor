package com.workbuddy.ashare.monitor.core.util

import java.util.Calendar
import java.util.TimeZone

/**
 * A 股交易时段判断（北京时间）：周一至周五 9:30-11:30、13:00-15:00。
 * 纯逻辑、无网络依赖，便于 JVM 单测。
 */
object TradingTime {
    private val TZ = TimeZone.getTimeZone("Asia/Shanghai")

    /** 当前（或指定时刻）是否处于连续竞价交易时段。 */
    fun isTradingNow(nowMillis: Long = System.currentTimeMillis()): Boolean {
        val c = Calendar.getInstance(TZ).apply { timeInMillis = nowMillis }
        val dow = c.get(Calendar.DAY_OF_WEEK)
        if (dow == Calendar.SATURDAY || dow == Calendar.SUNDAY) return false
        val minutes = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
        return minutes in (9 * 60 + 30)..(11 * 60 + 30) || minutes in (13 * 60)..(15 * 60)
    }

    /**
     * 由交易所返回的 yyyyMMdd 日期 + HHmmss 时间生成 asOf 文案。
     * 交易时段显示到分钟；非交易时段标注「收盘」，让用户明确这是隔日/最近交易日数据。
     */
    fun asOf(dateCompact: String, timeCompact: String, trading: Boolean = isTradingNow()): String {
        if (dateCompact.length != 8) return ""
        val d = "${dateCompact.substring(0, 4)}-${dateCompact.substring(4, 6)}-${dateCompact.substring(6, 8)}"
        return if (trading && timeCompact.length >= 4)
            "$d ${timeCompact.substring(0, 2)}:${timeCompact.substring(2, 4)}"
        else "$d 收盘"
    }

    /** 由 yyyyMMdd（日K date）生成收盘 asOf 文案。 */
    fun asOfClose(dateCompact: String): String {
        if (dateCompact.length != 8) return dateCompact
        return "${dateCompact.substring(0, 4)}-${dateCompact.substring(4, 6)}-${dateCompact.substring(6, 8)} 收盘"
    }
}
