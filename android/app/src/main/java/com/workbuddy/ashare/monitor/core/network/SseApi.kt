package com.workbuddy.ashare.monitor.core.network

import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * 上交所行情云一手接口（交易所原始行情，非媒体转述）。
 * 快照：/v1/sh1/snap/{code}
 * 日线：/v1/sh1/dayk/{code}
 */
object SseApi {
    private const val BASE = "https://yunhq.sse.com.cn:32042"
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
    private val gson = Gson()

    private data class SnapResp(
        @SerializedName("code") val code: String? = null,
        @SerializedName("date") val date: String? = null,
        @SerializedName("time") val time: String? = null,
        @SerializedName("snap") val snap: List<Any>? = null
    )

    private data class DayKResp(@SerializedName("kline") val kline: List<List<Any>>? = null)

    private suspend fun get(url: String): String = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).header("User-Agent", "Mozilla/5.0").build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw java.io.IOException("HTTP ${resp.code}")
            resp.body?.string() ?: throw java.io.IOException("空响应")
        }
    }

    /** 指数快照：返回 name / val / chg / ts。 */
    suspend fun snapshot(code: String): Snapshot? = withContext(Dispatchers.IO) {
        try {
            val url = "$BASE/v1/sh1/snap/$code?select=code%2Cname%2Clast%2Cchg_rate%2Cprev_close%2Copen%2Chigh%2Clow"
            val resp = gson.fromJson(get(url), SnapResp::class.java)
            val s = resp.snap ?: return@withContext null
            if (s.size < 4) return@withContext null
            val price = (s[2] as? Number)?.toDouble() ?: return@withContext null
            val chg = (s[3] as? Number)?.toDouble() ?: return@withContext null
            if (price <= 0) return@withContext null
            Snapshot(
                name = s[1].toString(),
                value = String.format(java.util.Locale.CHINA, "%.2f", price),
                change = (if (chg >= 0) "+" else "") + String.format(java.util.Locale.CHINA, "%.2f%%", chg),
                timestamp = "${resp.date ?: ""} ${resp.time ?: ""}".trim()
            )
        } catch (e: Exception) { null }
    }

    /** 日线：返回原始 kline，每行为 [date, open, low, high, close, volume, amount, ...]。 */
    suspend fun dayK(code: String, begin: Int = -130, end: Int = -1): List<List<Any>>? = withContext(Dispatchers.IO) {
        try {
            val url = "$BASE/v1/sh1/dayk/$code?select=date%2Copen%2Chigh%2Clow%2Cclose%2Cvolume%2Camount&begin=$begin&end=$end"
            val resp = gson.fromJson(get(url), DayKResp::class.java)
            resp.kline?.takeIf { it.isNotEmpty() }
        } catch (e: Exception) { null }
    }

    data class Snapshot(val name: String, val value: String, val change: String, val timestamp: String)
}
