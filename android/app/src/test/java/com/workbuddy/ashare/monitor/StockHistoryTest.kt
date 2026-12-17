package com.workbuddy.ashare.monitor

import com.workbuddy.ashare.monitor.core.network.StockHistoryApi
import org.junit.Assert.*
import org.junit.Test

/** 个股历史日线解析（先验证）：把新浪日线 JSON 解析为 Indicators 期望的 kline 行格式。 */
class StockHistoryTest {

    private val sample = """
        [
          {"day":"2024-01-02","open":"10.0","high":"10.5","low":"9.8","close":"10.2","volume":"1000"},
          {"day":"2024-01-03","open":"10.2","high":"10.8","low":"10.1","close":"10.6","volume":"1200"}
        ]
    """.trimIndent()

    @Test
    fun `解析新浪日线为kline行且字段顺序正确`() {
        val kline = StockHistoryApi.parseSinaKline(sample)
        assertEquals(2, kline.size)
        val row = kline[0]
        // 索引：0=date 1=open 2=low 3=high 4=close 5=volume 6=amount
        assertEquals("2024-01-02", row[0])
        assertEquals(10.0, (row[1] as Number).toDouble(), 0.0001)
        assertEquals(9.8, (row[2] as Number).toDouble(), 0.0001)   // low
        assertEquals(10.5, (row[3] as Number).toDouble(), 0.0001)  // high
        assertEquals(10.2, (row[4] as Number).toDouble(), 0.0001)  // close
    }

    @Test
    fun `非法或空JSON返回空列表`() {
        assertTrue(StockHistoryApi.parseSinaKline("not json").isEmpty())
        assertTrue(StockHistoryApi.parseSinaKline("[]").isEmpty())
    }

    @Test
    fun `市场前缀覆盖沪深北`() {
        assertEquals("sh", StockHistoryApi.prefix("600000"))
        assertEquals("sz", StockHistoryApi.prefix("000001"))
        assertEquals("sz", StockHistoryApi.prefix("300750"))
        assertEquals("bj", StockHistoryApi.prefix("830799"))
    }
}
