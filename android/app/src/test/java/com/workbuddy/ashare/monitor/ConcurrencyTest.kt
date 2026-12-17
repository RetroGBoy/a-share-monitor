package com.workbuddy.ashare.monitor

import com.workbuddy.ashare.monitor.core.util.mapConcurrent
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import kotlin.system.measureTimeMillis

/**
 * 并发链路的"先验证"测试。
 * 复现验收报告缺陷 A：批量请求串行导致延迟叠加。
 * 6 个请求各 120ms：串行需 ~720ms，并发应 ~120ms。阈值 400ms 区分二者。
 */
class ConcurrencyTest {

    @Test
    fun `批量请求应并发执行且保持顺序`() = runBlocking {
        val input = listOf("a", "b", "c", "d", "e", "f")
        val elapsed = measureTimeMillis {
            val result = input.mapConcurrent { key ->
                delay(120) // 模拟单次网络往返
                key.uppercase()
            }
            assertEquals(listOf("A", "B", "C", "D", "E", "F"), result)
        }
        assertTrue(
            "批量请求必须并发（6×120ms 串行≈720ms，实测 ${elapsed}ms）",
            elapsed < 400
        )
    }

    @Test
    fun `空集合并发返回空`() = runBlocking {
        val result = emptyList<String>().mapConcurrent { it }
        assertTrue(result.isEmpty())
    }

    @Test
    fun `并发应保持输入顺序不因完成先后错乱`() = runBlocking {
        val result = (1..5).mapConcurrent { i ->
            delay((6 - i) * 20L) // 故意倒序完成
            i * 10
        }
        assertEquals(listOf(10, 20, 30, 40, 50), result)
    }
}
