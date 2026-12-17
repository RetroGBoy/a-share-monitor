package com.workbuddy.ashare.monitor.domain.analysis

import com.workbuddy.ashare.monitor.core.model.FeedItem
import com.workbuddy.ashare.monitor.core.model.Holding
import com.workbuddy.ashare.monitor.core.model.MonthlyEvent
import com.workbuddy.ashare.monitor.core.network.DynamicFeedApi

/**
 * 月度重大事项与风险研判引擎（纯逻辑，无 Android/网络依赖）。
 *
 * 输入是动态抓取的真实资讯（新浪滚动新闻 + 巨潮一手公告），本引擎只做：
 *  1) 按月份聚合；2) 与持仓代码/名称关联；3) 生成条件句研判（决策参考）。
 * 绝不改写原始标题/时间/来源，研判一律为条件句并提示核查一手原文。
 */

/** 重大事项类别筛选清单。 */
fun riskCategories(): List<String> = listOf("全部", "减持", "解禁", "风险", "政策", "重组", "业绩", "资讯")

/** 类别风险等级（用于排序与配色）。数字越大越需关注。 */
fun categorySeverity(category: String): Int = when (category) {
    "风险" -> 5
    "减持" -> 4
    "解禁" -> 4
    "重组" -> 3
    "政策" -> 3
    "业绩" -> 2
    "回购增持" -> 1
    else -> 0
}

/**
 * 将动态资讯按代码/名称关联到持仓。命中则 linked=true 并写回关联标注。
 */
fun linkFeedToHoldings(items: List<FeedItem>, holdings: List<Holding>): List<FeedItem> {
    if (holdings.isEmpty()) return items
    val codes = holdings.map { it.code }.toSet()
    val names = holdings.map { it.name.trim() }.filter { it.isNotBlank() }
    return items.map { item ->
        val hitCode = item.code.isNotBlank() && item.code in codes
        val hitName = names.any { n -> item.title.contains(n) }
        if (hitCode || hitName) {
            item.copy(linked = true, category = item.category)
        } else item
    }
}

/** 按类别筛选（"全部"不过滤）。 */
fun filterByCategory(items: List<FeedItem>, category: String): List<FeedItem> =
    if (category == "全部") items else items.filter { it.category == category }

/**
 * 按月份聚合为月度事件。月份由 ts 生成；组内按「持仓关联 > 风险等级 > 时间」排序。
 * 只保留能解析出月份（ts>0）的条目，避免无效时间污染时间轴。
 */
fun groupByMonth(items: List<FeedItem>): List<MonthlyEvent> {
    val grouped = LinkedHashMap<String, MutableList<FeedItem>>()
    items.forEach { item ->
        val month = DynamicFeedApi.fmtMonth(item.ts)
        if (month.isBlank()) return@forEach
        grouped.getOrPut(month) { mutableListOf() }.add(item)
    }
    return grouped.entries
        .sortedByDescending { it.key } // 最近月份在前
        .map { (month, list) ->
            MonthlyEvent(month, list.sortedWith(
                compareByDescending<FeedItem> { it.linked }
                    .thenByDescending { categorySeverity(it.category) }
                    .thenByDescending { it.ts }
            ))
        }
}

/**
 * 生成单条事项的确定性研判（无「中性/待核查」）。
 * 用决策引擎给出确定方向 + 五维影响 + 信源核实等级 + 海内外识别。
 */
fun assessEvent(item: FeedItem): String {
    val v = decide(item)
    val linkPrefix = if (item.linked) "【关联持仓】" else "【市场信息】"
    val dims = v.dimensions.joinToString("；") { "${it.name}=${it.direction.name}" }
    return "$linkPrefix${v.headline}｜$dims｜${v.dominate}｜${v.action}｜信源=${v.grade.label}"
}
