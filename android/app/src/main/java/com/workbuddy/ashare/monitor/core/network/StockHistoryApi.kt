package com.workbuddy.ashare.monitor.core.network

import com.google.gson.Gson
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * 个股历史日线源（新浪财经，第三方真实成交数据，非交易所一手）。
 * 用于持仓个股策略评估：A 股沪深北均覆盖。解析为纯函数，便于 JVM 单测。
 */
object StockHistoryApi {
    const val SOURCE = "新浪财经日线（第三方真实行情，非交易所一手）"

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()
    private val gson = Gson()

    /** A股代码 -> 新浪市场前缀。 */
    fun prefix(code: String): String = when {
        code.startsWith("60") || code.startsWith("68") || code.startsWith("9") ||
            code.startsWith("50") || code.startsWith("51") || code.startsWith("56") || code.startsWith("58") -> "sh"
        code.startsWith("8") || code.startsWith("4") || code.startsWith("92") -> "bj"
        else -> "sz"
    }

    /**
     * 解析新浪 KLine JSON 为 Indicators 期望的行格式：
     * [date, open, low, high, close, volume, amount]（索引与 SseApi.dayK 对齐）。
     */
    fun parseSinaKline(json: String): List<List<Any>> {
        return try {
            val arr = JsonParser.parseString(json).asJsonArray
            arr.mapNotNull { el ->
                val o = el.asJsonObject
                val day = o.get("day")?.asString
                val open = o.get("open")?.asString?.toDoubleOrNull()
                val high = o.get("high")?.asString?.toDoubleOrNull()
                val low = o.get("low")?.asString?.toDoubleOrNull()
                val close = o.get("close")?.asString?.toDoubleOrNull()
                val vol = o.get("volume")?.asString?.toDoubleOrNull()
                if (day != null && open != null && high != null && low != null && close != null && vol != null)
                    // 与 SseApi 行结构一致：date,open,low,high,close,volume,amount
                    listOf(day, open, low, high, close, vol, (close * vol))
                else null
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** 抓取个股最近约 130 根日线。 */
    suspend fun dayK(code: String, datalen: Int = 130): List<List<Any>>? = withContext(Dispatchers.IO) {
        try {
            val symbol = prefix(code) + code
            val url = "https://money.finance.sina.com.cn/quotes_service/api/json_v2.php/" +
                "CN_MarketData.getKLineData?symbol=$symbol&scale=240&ma=no&datalen=$datalen"
            val req = Request.Builder().url(url).header("User-Agent", "Mozilla/5.0").build()
            val body = client.newCall(req).execute().use { it.body?.string() ?: "" }
            parseSinaKline(body).takeIf { it.isNotEmpty() }
        } catch (e: Exception) {
            null
        }
    }
}
