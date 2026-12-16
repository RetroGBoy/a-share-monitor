package com.workbuddy.ashare.monitor

import com.workbuddy.ashare.monitor.core.storage.AppPrefs
import org.junit.Assert.*
import org.junit.Test

/** 首页自动刷新间隔软下限纯函数单测（JVM，无需模拟器）。 */
class AutoRefreshTest {

    @Test
    fun `正常间隔原样保留`() {
        assertEquals(3000L, AppPrefs.clampRefresh(3000L))
        assertEquals(10000L, AppPrefs.clampRefresh(10000L))
    }

    @Test
    fun `五毫秒被提升到一千毫秒下限`() {
        // 用户要求的 5ms 在物理上无新数据且会触发限流，提升到最小 1000ms
        assertEquals(1000L, AppPrefs.clampRefresh(5L))
        assertEquals(1000L, AppPrefs.clampRefresh(0L))
        assertEquals(1000L, AppPrefs.clampRefresh(-1L))
    }

    @Test
    fun `恰好下限保留`() {
        assertEquals(1000L, AppPrefs.clampRefresh(1000L))
        assertEquals(1001L, AppPrefs.clampRefresh(1001L))
    }
}
