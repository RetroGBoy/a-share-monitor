package com.workbuddy.ashare.monitor.domain.calc

import com.google.gson.JsonObject
import com.workbuddy.ashare.monitor.core.data.*
import java.util.Calendar

/* ===== 情境评估（移植 condHit / evalScenarios） ===== */

data class CondDetail(val label: String, val hit: Boolean?)
data class ScenarioEval(
    val id: String, val cat: String, val type: String, val level: String, val name: String,
    val basis: String, val signal: String, val invalid: String, val action: String,
    val months: List<Int>, val status: String, val pct: Int, val coverage: Double,
    val condDetail: List<CondDetail>, val statWr: Double?, val statAvg: Double?
)

/** 移植 condHit：返回 null 表示未填。 */
fun condHit(m: Map<String, Any>, k: String, op: String, v: Any?): Boolean? {
    val cur = m[k] ?: return null
    val curStr = when (cur) {
        is Boolean -> if (cur) "true" else "false"
        is Number -> cur.toString()
        else -> cur.toString()
    }
    if (curStr.isEmpty()) return null
    if (op == "true") return cur is Boolean && cur || curStr == "1" || curStr == "true"
    if (op == "false") return cur is Boolean && !cur || curStr == "0" || curStr == "false"
    val cv = curStr.toDoubleOrNull() ?: return null
    val tv = v?.toString()?.toDoubleOrNull() ?: return null
    return when (op) {
        ">" -> cv > tv
        "<" -> cv < tv
        ">=" -> cv >= tv
        "<=" -> cv <= tv
        "==" -> cv == tv  // 原版字符串已被上方 NaN 检查拦截，此处仅数字相等（避免 45.0 vs 45 字符串差异）
        else -> null
    }
}

/** 移植 evalScenarios：季节情境按月触发；pattern 情境按数据指纹，覆盖≥60%且命中≥75%触发。 */
fun evalScenarios(month: Int, metrics: Map<String, Any>, lib: com.google.gson.JsonArray, monthStats: JsonObject?): List<ScenarioEval> {
    return lib.mapNotNull { el ->
        val sc = runCatching { el.asJsonObject }.getOrNull() ?: return@mapNotNull null
        val cat = sc.str("cat")
        if (cat == "season") {
            val months = sc.arrOf("months").mapNotNull { runCatching { it.asInt }.getOrNull() }
            val hit = month in months
            val stat = monthStats?.getAsJsonObject(month.toString())
            val wr = stat?.num("wr")?.takeIf { it > 0 }
            val avg = stat?.num("avg")?.takeIf { it > 0 }
            ScenarioEval(
                id = sc.str("id"), cat = cat, type = sc.str("type"), level = sc.str("level"),
                name = sc.str("name"), basis = sc.str("basis"), signal = sc.str("signal"),
                invalid = sc.str("invalid"), action = sc.str("action"), months = months,
                status = if (hit) "trigger" else "idle", pct = if (hit) (wr ?: 0.0).toInt() else 0,
                coverage = 1.0, condDetail = emptyList(), statWr = wr, statAvg = avg
            )
        } else {
            val conds = sc.arrOf("conds")
            val details = conds.map { c ->
                val co = c.asJsonObject
                CondDetail(co.str("label"), condHit(metrics, co.str("k"), co.str("op"), co.get("v")?.let { v ->
                    if (v.isJsonPrimitive) {
                        val p = v.asJsonPrimitive
                        when {
                            p.isBoolean -> p.asBoolean as Any
                            p.isNumber -> p.asNumber as Any
                            else -> p.asString as Any
                        }
                    } else null
                }))
            }
            val present = details.filter { it.hit != null }
            val hits = present.count { it.hit == true }
            val coverage = if (conds.size() > 0) present.size.toDouble() / conds.size() else 0.0
            val ratio = if (present.isNotEmpty()) hits.toDouble() / present.size else 0.0
            val status = when {
                coverage >= 0.6 && ratio >= 0.75 -> "trigger"
                present.size >= 2 && ratio >= 0.5 -> "watch"
                else -> "idle"
            }
            ScenarioEval(
                id = sc.str("id"), cat = cat, type = sc.str("type"), level = sc.str("level"),
                name = sc.str("name"), basis = sc.str("basis"), signal = sc.str("signal"),
                invalid = sc.str("invalid"), action = sc.str("action"), months = emptyList(),
                status = status, pct = (ratio * 100).toInt(), coverage = coverage,
                condDetail = details, statWr = null, statAvg = null
            )
        }
    }
}

/* ===== 季节窗口（移植 currentWindow） ===== */

data class WindowNow(val title: String, val desc: String, val win: String?)

fun currentWindow(month: Int, day: Int): WindowNow = when {
    month == 11 || month == 12 || (month == 1 && day <= 10) ->
        WindowNow("机构算年终账", "公募以自然年考核，年底是结构性分化与调仓博弈期。", "w1")
    month == 1 -> WindowNow("业绩预告排雷", "1/31前强制预告截止，回避高估值题材、转向高股息防御。", "w3")
    month == 2 -> WindowNow("春季躁动启动", "信贷开门红 + 信息空窗 + 政策预期，一年中最好的布局窗口之一。", "w4")
    month == 3 -> WindowNow("政策落地 · 见顶回落", "两会预期兑现、数据验证临近，逐步兑现浮盈。", "w6")
    month == 4 -> WindowNow("业绩验证 · 预期切换", "年报一季报密集披露，从讲故事转向看财报。", "w7")
    else -> WindowNow("稿子未覆盖窗口", "本日历基于原视频口播稿，5–10月内容未涉及，不做臆测。", null)
}

/* ===== 确定性事件推算（移植 nthWeekday / calcRecurring） ===== */

data class RecurringEvent(val whenText: String, val name: String, val desc: String, val market: String)

private fun nthWeekday(year: Int, month: Int, weekday: Int, n: Int): Pair<Int, Int> {
    // 返回 (月, 日)；month 1-12, weekday 0=Sun..6=Sat
    val cal = Calendar.getInstance().apply { set(year, month - 1, 1) }
    val firstDow = cal.get(Calendar.DAY_OF_WEEK) - 1 // 0=Sun
    val offset = (weekday - firstDow + 7) % 7
    val day = 1 + offset + (n - 1) * 7
    return month to day
}

fun calcRecurring(year: Int, month: Int, rules: com.google.gson.JsonArray): List<RecurringEvent> {
    val thirdFri = nthWeekday(year, month, 5, 3)
    val fourthWed = nthWeekday(year, month, 3, 4)
    val firstFri = nthWeekday(year, month, 5, 1)
    return rules.mapNotNull { el ->
        val r = runCatching { el.asJsonObject }.getOrNull() ?: return@mapNotNull null
        val calc = r.str("calc")
        val whenText = when (calc) {
            "thirdFriday" -> "${thirdFri.first}月${thirdFri.second}日"
            "fourthWednesday" -> "${fourthWed.first}月${fourthWed.second}日"
            "firstFriday" -> "${firstFri.first}月${firstFri.second}日"
            "day9" -> "${month}月9日前后"
            "midMonth" -> "${month}月中旬"
            else -> ""
        }
        RecurringEvent(whenText, r.str("name"), r.str("desc"), r.str("market"))
    }
}

/* ===== 板块打分（移植 rankSectors） ===== */

data class SectorRank(val name: String, val brief: String, val factors: Map<String, Int>, val total: Double)

fun rankSectors(
    sectors: com.google.gson.JsonArray,
    factorKeys: List<String>,
    weights: Map<String, Int>,
    langKey: String = "n"
): List<SectorRank> {
    val wsum = factorKeys.sumOf { weights[it] ?: 0 }.let { if (it == 0) 1 else it }
    return sectors.mapNotNull { el ->
        val s = runCatching { el.asJsonObject }.getOrNull() ?: return@mapNotNull null
        val fObj = s.objOf("f")
        val factors = factorKeys.associateWith { k -> fObj?.intOf(k) ?: 0 }
        val tot = factorKeys.sumOf { k -> (factors[k] ?: 0) * (weights[k] ?: 0) }.toDouble() / wsum * 4
        SectorRank(s.str("n"), s.str("b"), factors, tot)
    }.sortedByDescending { it.total }
}
