package com.workbuddy.ashare.monitor.core.util

import java.text.SimpleDateFormat
import java.util.*

/** 格式化工具：集中处理数值/日期展示，保证各视图一致。 */
object Format {
    fun signed(value: Double, digits: Int = 2): String =
        (if (value > 0) "+" else "") + String.format(Locale.CHINA, "%.${digits}f", value)

    fun fixed(value: Double, digits: Int = 1): String = String.format(Locale.CHINA, "%.${digits}f", value)

    fun nowStamp(): String =
        SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date())

    fun fullStamp(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).format(Date())

    /** 上交所 kline 日期 yyyymmdd -> yyyy-MM-dd。 */
    fun klineDate(raw: String): String = when (raw.length) {
        8 -> "${raw.substring(0,4)}-${raw.substring(4,6)}-${raw.substring(6,8)}"
        else -> raw
    }

    /** 从 "7–9成" 中提取中位成数。 */
    fun midOf(range: String): Double {
        val nums = Regex("\\d+(?:\\.\\d+)?").findAll(range).map { it.value.toDoubleOrNull() ?: 0.0 }.toList()
        return if (nums.isEmpty()) 0.0 else nums.average()
    }
}
