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

    /**
     * 个股原始数值快照（上交所一手）。带双重校验：
     *  1) 返回 code 必须等于请求 code；2) 名称不得含「指数」——避免深市代码 000001 被误当上证指数。
     * 字段顺序：code,name,last,chg_rate,prev_close,open,high,low
     */
    suspend fun stockSnapshot(code: String): StockSnap? = withContext(Dispatchers.IO) {
        try {
            val url = "$BASE/v1/sh1/snap/$code?select=code%2Cname%2Clast%2Cchg_rate%2Cprev_close%2Copen%2Chigh%2Clow"
            val resp = gson.fromJson(get(url), SnapResp::class.java)
            val s = resp.snap ?: return@withContext null
            if (s.size < 5) return@withContext null
            if (s[0].toString() != code) return@withContext null
            val name = s[1].toString()
            if (name.contains("指数")) return@withContext null
            val last = (s[2] as? Number)?.toDouble() ?: return@withContext null
            if (last <= 0) return@withContext null
            val chg = (s[3] as? Number)?.toDouble() ?: 0.0
            val prev = (s[4] as? Number)?.toDouble() ?: 0.0
            val date = resp.date ?: ""
            val time = resp.time ?: ""
            StockSnap(code, name, last, chg, prev,
                "$date $time".trim(), date, time)
        } catch (e: Exception) { null }
    }

    /**
     * 最近交易日收盘兜底：从日K取最后一根收盘价与涨跌幅。
     * 非交易时段 snap 若返回 name 为空/价格异常时用它补全「隔日最新收盘」。
     * 字段顺序：date,open,high,low,close,volume,amount。
     */
    suspend fun lastDayClose(code: String): DayClose? = withContext(Dispatchers.IO) {
        try {
            val k = dayK(code, begin = -6, end = -1) ?: return@withContext null
            val row = k.lastOrNull() ?: return@withContext null
            if (row.size < 5) return@withContext null
            val date = row[0].toString()
            val close = (row[4] as? Number)?.toDouble() ?: return@withContext null
            if (close <= 0) return@withContext null
            DayClose(code, close, date)
        } catch (e: Exception) { null }
    }

    data class DayClose(val code: String, val close: Double, val date: String)

    data class StockSnap(
        val code: String, val name: String, val last: Double,
        val chgRate: Double, val prevClose: Double, val timestamp: String,
        val date: String = "", val time: String = ""
    )
}
