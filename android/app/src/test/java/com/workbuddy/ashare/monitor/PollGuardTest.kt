package com.workbuddy.ashare.monitor

import com.workbuddy.ashare.monitor.core.util.PollGuard
import org.junit.Assert.*
import org.junit.Test

/** 轮询防叠加节奏守卫单测。 */
class PollGuardTest {

    @Test
    fun `默认间隔三秒且下限两秒`() {
        assertEquals(3000L, PollGuard.DEFAULT_INTERVAL_MS)
        assertEquals(2000L, PollGuard.MIN_INTERVAL_MS)
        assertEquals(2000L, PollGuard.clampInterval(500))
        assertEquals(3000L, PollGuard.clampInterval(3000))
    }

    @Test
    fun `刷新很快时按配置间隔走`() {
        // 刷新仅 300ms，远小于 3000ms 配置 → 维持配置间隔
        assertEquals(3000L, PollGuard.nextDelay(3000, 300))
    }

    @Test
    fun `刷新很慢时拉长间隔避免叠加`() {
        // 刷新耗时 5000ms > 3000ms 配置 → 必须拉长到 5500ms，杜绝重叠
        assertEquals(5500L, PollGuard.nextDelay(3000, 5000))
    }

    @Test
    fun `临界点等于配置间隔减缓冲时按配置走`() {
        assertEquals(3000L, PollGuard.nextDelay(3000, 2500))
        assertEquals(3001L, PollGuard.nextDelay(3000, 2501))
    }
}
