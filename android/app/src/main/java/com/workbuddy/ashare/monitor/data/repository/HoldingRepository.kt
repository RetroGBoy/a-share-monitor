package com.workbuddy.ashare.monitor.data.repository

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.workbuddy.ashare.monitor.core.model.CompanyNotice
import com.workbuddy.ashare.monitor.core.model.Holding
import com.workbuddy.ashare.monitor.core.model.HoldingQuote
import com.workbuddy.ashare.monitor.core.network.SseApi
import com.workbuddy.ashare.monitor.core.network.ThirdPartyQuoteApi
import com.workbuddy.ashare.monitor.core.storage.AppPrefs
import com.workbuddy.ashare.monitor.core.util.Format
import com.workbuddy.ashare.monitor.core.util.mapConcurrent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * 持仓一手数据仓库。
 *  - 行情：优先交易所一手（沪市上交所行情云、深市深交所官网 getTimeData/历史日K）。
 *          一手拿不到时，回落第三方行情平台的真实成交数据（腾讯财经/新浪财经），
 *          并在 source/note 明确标注为第三方真实行情、非交易所一手；全失败才 status=missing。
 *          第三方是真实市场数据，不是媒体二手加工结论。
 *  - 公告：巨潮资讯 hisAnnouncement/query（法定信息披露平台）近 90 天公告。
 *  - 持仓列表：本地持久化（用户 OCR/手动录入）。
 */
class HoldingRepository(private val prefs: AppPrefs) {

    companion object {
        const val KEY_HOLDINGS = "portfolio_holdings"
        private const val SZSE_TIME = "https://www.szse.cn/api/market/ssjjhq/getTimeData"
        private const val SZSE_HISTORY = "https://www.szse.cn/api/market/ssjjhq/getHistoryData"
        private const val CNINFO_QUERY = "https://www.cninfo.com.cn/new/hisAnnouncement/query"
    }

    private val gson = Gson()
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    // ---------- 持仓本地持久化 ----------
    fun loadHoldings(): List<Holding> = prefs.getObj<List<Holding>>(KEY_HOLDINGS) ?: emptyList()

    fun saveHoldings(list: List<Holding>) { prefs.put(KEY_HOLDINGS, list) }

    fun addHoldings(newOnes: List<Holding>): List<Holding> {
        val merged = LinkedHashMap<String, Holding>()
        loadHoldings().forEach { merged[it.code] = it }
        newOnes.filter { it.code.isNotBlank() }.forEach { merged[it.code] = it }
        val list = merged.values.toList()
        saveHoldings(list)
        return list
    }

    fun removeHolding(code: String): List<Holding> {
        val list = loadHoldings().filterNot { it.code == code }
        saveHoldings(list)
        return list
    }

    fun updateHolding(h: Holding): List<Holding> {
        val list = loadHoldings().map { if (it.code == h.code) h else it }
        saveHoldings(list)
        return list
    }

    // ---------- 一手行情 ----------
    /** 沪市：上交所行情云原始快照；非交易时段 name/价格异常时用日K最近收盘补全。 */
    private suspend fun shQuote(code: String): HoldingQuote = withContext(Dispatchers.IO) {
        val snap = SseApi.stockSnapshot(code)
        if (snap != null && snap.name.isNotBlank() && snap.last > 0) {
            val asOf = com.workbuddy.ashare.monitor.core.util.TradingTime.asOf(snap.date, snap.time)
            return@withContext HoldingQuote(code, snap.name, snap.last, snap.chgRate, snap.prevClose,
                "SH", "ok", "", "上交所行情云 · 原始快照", asOf)
        }
        // 非交易时段/异常：日K最近交易日收盘兜底（仍是一手，明确标注收盘价与日期）
        val dayClose = SseApi.lastDayClose(code)
        if (dayClose != null) {
            val asOf = com.workbuddy.ashare.monitor.core.util.TradingTime.asOfClose(dayClose.date)
            return@withContext HoldingQuote(code, snap?.name.orEmpty(), dayClose.close, 0.0, 0.0,
                "SH", "ok", "", "上交所行情云 · 最近交易日收盘", asOf)
        }
        // 一手未返回：回落第三方真实行情（明确标注，非交易所一手）
        fallbackThirdParty(code, "SH", snap?.name.orEmpty())?.let { return@withContext it }
        HoldingQuote(code, snap?.name.orEmpty(), status = "missing", market = "SH",
            note = "上交所一手与第三方行情均未返回（代码不存在/网络不可达）")
    }

    /** 深市：深交所官网一手分时接口；非交易时段用官方历史日K取最近收盘兜底。 */
    private suspend fun szQuote(code: String): HoldingQuote = withContext(Dispatchers.IO) {
        try {
            val url = "$SZSE_TIME?random=${System.currentTimeMillis()}&marketId=1&code=$code"
            val req = Request.Builder().url(url)
                .header("User-Agent", "Mozilla/5.0")
                .header("Referer", "https://www.szse.cn/")
                .build()
            val body = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw java.io.IOException("HTTP ${resp.code}")
                resp.body?.string() ?: throw java.io.IOException("空响应")
            }
            val root = gson.fromJson(body, JsonObject::class.java)
            val d = root?.getAsJsonObject("data")
            if (d != null && d.num("last") > 0) {
                val name = d.str("name")
                val prev = d.num("prevclose")
                val chg = d.num("changepercent")
                return@withContext HoldingQuote(code, name, d.num("last"), chg, prev, "SZ", "ok", "",
                    "深交所官网 · 一手分时", Format.nowStamp())
            }
        } catch (e: Exception) { /* 落到历史日K兜底 */ }

        // 非交易时段/分时不可达：深交所官方历史日K取最近交易日收盘（仍是一手）
        try {
            val url = "$SZSE_HISTORY?random=${System.currentTimeMillis()}&marketId=1&code=$code&cycleType=10"
            val req = Request.Builder().url(url)
                .header("User-Agent", "Mozilla/5.0").header("Referer", "https://www.szse.cn/").build()
            val body = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw java.io.IOException("HTTP ${resp.code}")
                resp.body?.string().orEmpty()
            }
            val arr = gson.fromJson(body, JsonObject::class.java)?.getAsJsonArray("data")
            if (arr != null && arr.size() > 0) {
                val last = arr[arr.size() - 1].asJsonObject
                val closeKey = listOf("close", "spj", "closingPrice").firstOrNull { last.has(it) }
                val close = closeKey?.let { last.num(it) } ?: 0.0
                if (close > 0) {
                    val dateKey = listOf("date", "jyrq", "tradeDate").firstOrNull { last.has(it) }
                    val date = dateKey?.let { last.get(it).takeIf { e -> !e.isJsonNull }?.asString } ?: ""
                    val nameKey = listOf("name", "zqjc").firstOrNull { last.has(it) }
                    val name = nameKey?.let { last.str(it) } ?: ""
                    return@withContext HoldingQuote(code, name, close, 0.0, 0.0, "SZ", "ok", "",
                        "深交所官网 · 最近交易日收盘",
                        com.workbuddy.ashare.monitor.core.util.TradingTime.asOfClose(date))
                }
            }
        } catch (e: Exception) { /* 落到缺失 */ }

        // 深交所一手未返回：回落第三方真实行情（用户允许的真实有效数据，明确标注非一手）
        fallbackThirdParty(code, "SZ", "")?.let { return@withContext it }
        HoldingQuote(code, status = "missing", market = "SZ",
            note = "深交所一手与第三方行情均未返回（非交易时段/限流/代码不存在）")
    }

    /** 第三方真实行情兜底：返回 status=ok 的 HoldingQuote，source 明确标注第三方来源。 */
    private suspend fun fallbackThirdParty(code: String, market: String, hintName: String): HoldingQuote? {
        val q = ThirdPartyQuoteApi.fetch(code) ?: return null
        val name = q.name.ifBlank { hintName }
        return HoldingQuote(code, name, q.price, q.changePct, q.prevClose, market, "ok", "",
            q.source, q.asOf)
    }

    suspend fun quote(code: String): HoldingQuote = withContext(Dispatchers.IO) {
        when {
            // 沪市：股票(60/68/9) + 场内基金(50/51/56/58) 均走上交所行情云原始快照
            code.startsWith("60") || code.startsWith("68") || code.startsWith("9") ||
                code.startsWith("50") || code.startsWith("51") || code.startsWith("56") || code.startsWith("58") -> shQuote(code)
            // 深市：股票(00/30/2) + 场内基金(15/16) 走深交所官网分时
            code.startsWith("00") || code.startsWith("30") || code.startsWith("2") ||
                code.startsWith("15") || code.startsWith("16") -> szQuote(code)
            code.startsWith("8") || code.startsWith("4") || code.startsWith("92") -> {
                // 北交所：直接走第三方真实行情（腾讯/新浪均覆盖 bj）
                fallbackThirdParty(code, "BJ", "") ?: HoldingQuote(code, status = "missing", market = "BJ",
                    note = "北交所一手接口待接入，第三方行情也未返回")
            }
            else -> HoldingQuote(code, status = "missing", note = "无法识别市场 / 场外基金无实时行情，未取到数据")
        }
    }

    suspend fun quotes(holdings: List<Holding>): List<HoldingQuote> = withContext(Dispatchers.IO) {
        holdings.mapConcurrent { quote(it.code) }
    }

    // ---------- 重大变动（法定披露公告） ----------
    suspend fun notices(code: String, pageSize: Int = 6): List<CompanyNotice> = withContext(Dispatchers.IO) {
        try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA)
            val end = Date()
            val start = Date(end.time - 90L * 24 * 3600 * 1000)
            val seDate = "${sdf.format(start)}~${sdf.format(end)}"
            // 巨潮 orgId 规则：沪市 gssh0+code，深市 gssz+code；先按 stock 精确查
            val orgId = if (code.startsWith("6")) "gssh0$code" else "gssz$code"
            val form = FormBody.Builder()
                .add("pageNum", "1").add("pageSize", pageSize.toString())
                .add("column", if (code.startsWith("6")) "sse" else "szse")
                .add("tabName", "fulltext").add("plate", "")
                .add("stock", "$code,$orgId")
                .add("searchkey", "").add("secid", "").add("category", "")
                .add("trade", "").add("seDate", seDate)
                .add("sortName", "time").add("sortType", "desc").add("isHLtitle", "true")
                .build()
            val req = Request.Builder().url(CNINFO_QUERY)
                .header("User-Agent", "Mozilla/5.0")
                .header("Referer", "https://www.cninfo.com.cn/")
                .addHeader("X-Requested-With", "XMLHttpRequest")
                .post(form).build()
            val body = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw java.io.IOException("HTTP ${resp.code}")
                resp.body?.string() ?: throw java.io.IOException("空响应")
            }
            val arr = gson.fromJson(body, JsonObject::class.java)
                ?.getAsJsonArray("announcements") ?: return@withContext emptyList()
            val out = mutableListOf<CompanyNotice>()
            for (el in arr) {
                val o = el.asJsonObject
                val title = o.str("announcementTitle")
                if (title.isBlank()) continue
                out += CompanyNotice(
                    code = code,
                    title = title,
                    time = o.num("announcementTime").let { ts ->
                        if (ts > 0) sdf.format(Date(ts.toLong())) else ""
                    },
                    category = categorize(title),
                    url = o.str("adjunctUrl").let { if (it.isEmpty()) "" else "https://static.cninfo.com.cn/$it" }
                )
            }
            out
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun categorize(title: String): String = when {
        title.contains("业绩预告") || title.contains("业绩预增") || title.contains("业绩预减") -> "业绩"
        title.contains("分红") || title.contains("权益分派") || title.contains("利润分配") -> "分红"
        title.contains("重组") || title.contains("收购") || title.contains("重大资产") -> "重组"
        title.contains("增持") || title.contains("减持") -> "股东增减持"
        title.contains("风险") || title.contains("立案") || title.contains("问询") -> "风险"
        title.contains("回购") -> "回购"
        else -> "其他公告"
    }
}

private fun JsonObject.str(key: String): String =
    this.get(key)?.takeIf { !it.isJsonNull }?.asString ?: ""

private fun JsonObject.num(key: String): Double =
    this.get(key)?.takeIf { !it.isJsonNull && it.isJsonPrimitive }
        ?.asString?.toDoubleOrNull() ?: 0.0
