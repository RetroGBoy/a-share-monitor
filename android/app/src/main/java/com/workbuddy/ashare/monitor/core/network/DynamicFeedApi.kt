package com.workbuddy.ashare.monitor.core.network

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.workbuddy.ashare.monitor.core.model.FeedItem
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
 * 动态资讯抓取源（实时刷新，非写死）：
 *  - 新闻/政策：新浪财经滚动接口（真实发布的财经资讯，带发布时间与原文链接）。
 *  - 重大事项：巨潮资讯法定披露平台按关键词查询（减持/解禁/风险/重组等一手公告）。
 *
 * 立场声明：
 *  - 新闻来自公开资讯平台，是「真实发布的信息」，但属媒体渠道，标注来源且不等于交易所一手；
 *  - 公告来自巨潮法定披露，是一手原文标题与代码，数据真实；
 *  - 所有解析函数为纯函数（无 Android/网络依赖），便于 JVM 单测；
 *  - 研判/分类只在领域层做条件句推演，绝不篡改原始标题与时间。
 */
object DynamicFeedApi {
    const val SOURCE_NEWS = "新浪财经滚动（实时资讯 · 媒体渠道，非交易所一手）"
    const val SOURCE_CNINFO = "巨潮资讯法定披露（一手公告原文）"

    private const val SINA_ROLL = "https://feed.mix.sina.com.cn/api/roll/get?pageid=153&lid=2516&k=&num=40&page=1"
    private const val CNINFO_QUERY = "https://www.cninfo.com.cn/new/hisAnnouncement/query"

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()
    private val gson = Gson()

    /** unix 秒 -> yyyy-MM-dd HH:mm 显示串。 */
    fun fmtTime(ts: Long): String = if (ts <= 0) "" else
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(Date(ts * 1000))

    /** unix 秒 -> yyyy-MM 归月键。 */
    fun fmtMonth(ts: Long): String = if (ts <= 0) "" else
        SimpleDateFormat("yyyy-MM", Locale.CHINA).format(Date(ts * 1000))

    /**
     * 解析新浪滚动 JSON：取 result.data[] 的 title/url/ctime/media_name。
     * 分类由标题关键词判定（政策/风险/其他），研判留给领域层。
     */
    fun parseSinaRoll(json: String): List<FeedItem> {
        val out = mutableListOf<FeedItem>()
        try {
            val root = gson.fromJson(json, JsonObject::class.java) ?: return out
            val arr = root.getAsJsonObject("result")?.getAsJsonArray("data") ?: return out
            for (el in arr) {
                val o = el.asJsonObject
                val title = o.str("title")
                if (title.isBlank()) continue
                val ts = o.str("ctime").toLongOrNull() ?: 0L
                val media = o.str("media_name")
                out += FeedItem(
                    title = stripHtml(title),
                    time = fmtTime(ts),
                    ts = ts,
                    source = SOURCE_NEWS,
                    url = o.str("url"),
                    category = classifyNews(title)
                )
            }
        } catch (_: Exception) { /* 解析失败返回已收集部分 */ }
        return out
    }

    /**
     * 解析巨潮关键词公告 JSON：announcements[] 的 secCode/secName/title/time/adjunctUrl。
     * category 由调用方按查询关键词传入（减持/解禁/风险...），保持一手标题原文。
     */
    fun parseCninfo(json: String, category: String): List<FeedItem> {
        val out = mutableListOf<FeedItem>()
        try {
            val root = gson.fromJson(json, JsonObject::class.java) ?: return out
            val arr = root.getAsJsonArray("announcements") ?: return out
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA)
            for (el in arr) {
                val o = el.asJsonObject
                val title = stripHtml(o.str("announcementTitle"))
                if (title.isBlank()) continue
                val ts = o.str("announcementTime").toLongOrNull() ?: 0L
                out += FeedItem(
                    title = title,
                    time = if (ts > 0) sdf.format(Date(ts)) else "",
                    ts = ts,
                    source = SOURCE_CNINFO,
                    url = o.str("adjunctUrl").let { if (it.isEmpty()) "" else "https://static.cninfo.com.cn/$it" },
                    category = category,
                    code = o.str("secCode"),
                    name = stripHtml(o.str("secName"))
                )
            }
        } catch (_: Exception) { /* 返回已收集部分 */ }
        return out
    }

    /** 新闻标题 -> 类别（政策 / 风险 / 其他），纯函数。 */
    fun classifyNews(title: String): String {
        // 风险事件优先：一条"证监会立案调查"应归风险而非政策（立案/处罚是明确利空）。
        val risk = Regex("立案|处罚|退市|爆雷|违约|问询|警示函|亏损|下调|减持|解禁|质押|冻结|风险提示")
        if (risk.containsMatchIn(title)) return "风险"
        val policy = Regex("政策|国常会|政治局|央行|证监会|降准|降息|财政|监管|规划|发改委|工信部|国务院|监管总局")
        if (policy.containsMatchIn(title)) return "政策"
        return "资讯"
    }

    /** 公告标题 -> 重大事项类别（一手公告分类，纯函数）。 */
    fun classifyNotice(title: String): String = when {
        Regex("减持|减少持股|权益变动").containsMatchIn(title) -> "减持"
        Regex("限售|解禁|上市流通|解除限售").containsMatchIn(title) -> "解禁"
        Regex("风险|立案|问询|警示|处罚|退市|关注函").containsMatchIn(title) -> "风险"
        Regex("重组|收购|重大资产|合并").containsMatchIn(title) -> "重组"
        Regex("业绩|预增|预减|年报|半年报|季报").containsMatchIn(title) -> "业绩"
        Regex("回购|增持").containsMatchIn(title) -> "回购增持"
        else -> "其他"
    }

    private fun stripHtml(s: String): String = s
        .replace("<em>", "").replace("</em>", "")
        .replace("&nbsp;", " ").replace(Regex("<[^>]+>"), "").trim()

    private suspend fun get(url: String, referer: String? = null): String = withContext(Dispatchers.IO) {
        val b = Request.Builder().url(url).header("User-Agent", "Mozilla/5.0")
        referer?.let { b.header("Referer", it) }
        client.newCall(b.build()).execute().use { resp ->
            if (!resp.isSuccessful) throw java.io.IOException("HTTP ${resp.code}")
            resp.body?.string() ?: throw java.io.IOException("空响应")
        }
    }

    /** 拉取实时财经滚动新闻。 */
    suspend fun fetchNews(): List<FeedItem> = withContext(Dispatchers.IO) {
        try { parseSinaRoll(get(SINA_ROLL, "https://finance.sina.com.cn")) } catch (_: Exception) { emptyList() }
    }

    /**
     * 拉取巨潮关键词一手公告（近 90 天）。
     * @param keyword 巨潮检索词；@param category 归类标签（减持/解禁/风险...）
     */
    suspend fun fetchNotices(keyword: String, category: String, pageSize: Int = 20): List<FeedItem> =
        withContext(Dispatchers.IO) {
            try {
                val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA)
                val end = Date(); val start = Date(end.time - 90L * 24 * 3600 * 1000)
                val seDate = "${sdf.format(start)}~${sdf.format(end)}"
                val form = FormBody.Builder()
                    .add("pageNum", "1").add("pageSize", pageSize.toString())
                    .add("column", "szse").add("tabName", "fulltext").add("plate", "")
                    .add("stock", "").add("searchkey", keyword).add("secid", "").add("category", "")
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
                    resp.body?.string().orEmpty()
                }
                parseCninfo(body, category)
            } catch (_: Exception) { emptyList() }
        }

    /**
     * 聚合全部动态源：新闻 + 减持/解禁/风险一手公告，按标题去重。
     */
    suspend fun fetchAll(): List<FeedItem> = withContext(Dispatchers.IO) {
        val batches = listOf<suspend () -> List<FeedItem>>(
            { fetchNews() },
            { fetchNotices("减持", "减持") },
            { fetchNotices("限售股份上市流通", "解禁") },
            { fetchNotices("风险提示", "风险") }
        ).mapConcurrent { it() }
        val all = batches.flatten()
        val seen = HashSet<String>()
        all.filter { it.title.isNotBlank() && seen.add(it.title) }
    }
}

private fun JsonObject.str(key: String): String =
    this.get(key)?.takeIf { !it.isJsonNull }?.asString ?: ""
