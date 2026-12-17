package com.workbuddy.ashare.monitor.core.util

/**
 * 轮询节奏守卫（纯逻辑，可 JVM 单测）。
 *
 * 背景：AlertViewModel 早期实现用 `while{ delay(interval); launch{ refresh() } }`，
 * refresh 另起协程且不等待完成。当单次刷新耗时 > interval 时请求不断叠加，
 * 造成网络拥塞、限流、耗电与数据竞态。
 *
 * 本守卫给出"下一次应等待的间隔"：刷新耗时越长，间隔越大，并以最小间隔为下限，
 * 保证任意两次刷新的实际间隔 >= 单次刷新耗时 + 静默缓冲，从节奏上杜绝叠加。
 */
object PollGuard {
    const val DEFAULT_INTERVAL_MS = 3000L
    const val MIN_INTERVAL_MS = 2000L
    const val SILENCE_BUFFER_MS = 500L

    fun clampInterval(ms: Long): Long = ms.coerceAtLeast(MIN_INTERVAL_MS)

    /**
     * 计算下一轮刷新前应等待的时间。
     * @param configuredInterval 用户配置的（已 clamp）间隔
     * @param lastCostMs 上一次刷新实际耗时
     * 返回 max(configuredInterval, lastCostMs + SILENCE_BUFFER_MS)：
     * 既尊重用户节奏，又保证不会在上次未完成时再次触发。
     */
    fun nextDelay(configuredInterval: Long, lastCostMs: Long): Long =
        maxOf(configuredInterval, lastCostMs + SILENCE_BUFFER_MS)
}
