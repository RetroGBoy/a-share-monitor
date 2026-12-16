package com.workbuddy.ashare.monitor.core.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.nio.charset.Charset
import java.util.concurrent.TimeUnit

/**
 * 第三方真实行情兜底源（腾讯财经 / 新浪财经公开行情接口）。
 *
 * 立场声明：仅当交易所一手接口（上交所行情云 / 深交所官网）未返回时启用；
 * 抓取的是行情平台发布的**真实市场成交数据**，不是媒体二手加工结论。
 * 每条数据都带 source 字段，明确标注为第三方行情，绝不冒充交易所一手。
 *
 * 解析函数均为纯函数（无 Android/网络依赖），便于 JVM 单测。
 */
object ThirdPartyQuoteApi {
    /** 第三方行情快照。字段对齐 HoldingQuote，便于仓库层直接转换。 */
    data class ExtQuote(
        val code: String,
        val name: String,
        val price: Double,
        val changePct: Double,
        val prevClose: Double,
        val source: String,
        val asOf: String,
        val timestamp: String = ""
    )

    const val SOURCE_TENCENT = "腾讯财经行情（第三方真实行情，非交易所一手）"
    const val SOURCE_SINA = "新浪财经行情（第三方真实行情，非交易所一手）"

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    /** A 股代码 -> 行情平台市场前缀。沪市 sh / 深市 sz / 北交所 bj。 */
    fun marketPrefix(code: String): String = when {
        code.startsWith("60") || code.startsWith("68") || code.startsWith("9") ||
            code.startsWith("50") || code.startsWith("51") || code.startsWith("56") || code.startsWith("58") -> "sh"
        code.startsWith("00") || code.startsWith("30") || code.startsWith("2") ||
            code.startsWith("15") || code.startsWith("16") -> "sz"
        code.startsWith("8") || code.startsWith("4") || code.startsWith("92") -> "bj"
        else -> "sz"
    }

    /** 把 14 位时间戳 yyyyMMddHHmmss 格式化为显示串；兼容新浪的 date+time。 */
    fun formatTs(raw: String): String {
        val t = raw.trim()
        if (t.length >= 14 && t.all { it.isDigit() }) {
            return "${t.substring(0, 4)}-${t.substring(4, 6)}-${t.substring(6, 8)} " +
                "${t.substring(8, 10)}:${t.substring(10, 12)}"
        }
        if (t.length == 8 && t.all { it.isDigit() }) {
            return "${t.substring(0, 4)}-${t.substring(4, 6)}-${t.substring(6, 8)}"
        }
        return t
    }

    /**
     * 解析腾讯行情原始响应：v_sz000001="51~名称~代码~现价~昨收~...~时间戳~涨跌~涨跌幅~..."
     * 字段以 ~ 分隔；关键下标：1=名称 2=代码 3=现价 4=昨收 30=时间戳 32=涨跌幅。
     */
    fun parseTencent(raw: String, expectedCode: String): ExtQuote? {
        val body = raw.substringAfter('"', "").substringBefore('"')
        if (body.isBlank()) return null
        val f = body.split("~")
        if (f.size < 33) return null
        val code = f.getOrNull(2)?.trim().orEmpty()
        if (code != expectedCode) return null
        val name = f[1].trim()
        val price = f[3].toDoubleOrNull() ?: return null
        if (price <= 0.0) return null
        val prev = f.getOrNull(4)?.toDoubleOrNull() ?: 0.0
        val ts = f.getOrNull(30).orEmpty()
        var chg = f.getOrNull(32)?.toDoubleOrNull()
        if (chg == null && prev > 0.0) chg = (price - prev) / prev * 100.0
        return ExtQuote(code, name, price, chg ?: 0.0, prev,
            SOURCE_TENCENT, formatTs(ts), ts)
    }

    /**
     * 解析新浪行情原始响应：var hq_str_sz000001="名称,今开,昨收,现价,最高,最低,...,日期,时间,..."
     * 字段以逗号分隔；关键下标：0=名称 2=昨收 3=现价 30=日期 31=时间。
     */
    fun parseSina(raw: String, expectedCode: String): ExtQuote? {
        val body = raw.substringAfter('"', "").substringBefore('"')
        if (body.isBlank()) return null
        val f = body.split(",")
        if (f.size < 4) return null
        val name = f[0].trim()
        val price = f.getOrNull(3)?.toDoubleOrNull() ?: return null
        if (price <= 0.0) return null
        val prev = f.getOrNull(2)?.toDoubleOrNull() ?: 0.0
        val chg = if (prev > 0.0) (price - prev) / prev * 100.0 else 0.0
        val date = f.getOrNull(30).orEmpty()
        val time = f.getOrNull(31).orEmpty()
        val ts = "$date $time".trim()
        return ExtQuote(expectedCode, name, price, chg, prev,
            SOURCE_SINA, formatTs(date).let { if (time.isNotBlank()) "$it ${time.take(5)}" else it }, ts)
    }

    /** 抓取单只代码：腾讯优先，失败回落新浪。全部为真实行情，标注第三方来源。 */
    suspend fun fetch(code: String): ExtQuote? = withContext(Dispatchers.IO) {
        val sym = marketPrefix(code) + code
        // 腾讯：GBK 编码
        try {
            val req = Request.Builder()
                .url("https://qt.gtimg.cn/q=$sym")
                .header("User-Agent", "Mozilla/5.0").build()
            val bytes = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw java.io.IOException("HTTP ${resp.code}")
                resp.body?.bytes() ?: throw java.io.IOException("空响应")
            }
            val text = String(bytes, Charset.forName("GBK"))
            val q = parseTencent(text, code)
            if (q != null) return@withContext q
        } catch (_: Exception) { /* 回落新浪 */ }

        // 新浪：GBK 编码 + Referer
        try {
            val req = Request.Builder()
                .url("https://hq.sinajs.cn/list=$sym")
                .header("User-Agent", "Mozilla/5.0")
                .header("Referer", "https://finance.sina.com.cn").build()
            val bytes = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw java.io.IOException("HTTP ${resp.code}")
                resp.body?.bytes() ?: throw java.io.IOException("空响应")
            }
            val text = String(bytes, Charset.forName("GBK"))
            val q = parseSina(text, code)
            if (q != null) return@withContext q
        } catch (_: Exception) { /* 返回 null */ }
        null
    }
}
