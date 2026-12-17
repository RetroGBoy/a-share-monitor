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
 * 生成单条事项的条件句研判（决策参考，非结论）。
 * 结合：是否关联持仓 + 事项类别 + 是否政策/风险关键词。
 */
fun assessEvent(item: FeedItem): String {
    val link = if (item.linked) "该事项与你持仓相关，" else "该事项为市场层面信息，"
    val body = when (item.category) {
        "减持" -> "若为你持仓股的股东减持，需关注减持比例、方式与期限；供给与情绪压力可能压制短期股价，结合量能变化判断承接力。"
        "解禁" -> "若为限售股上市流通，需核查解禁规模与股东类型；解禁不等于立即减持，但预期可能影响估值，留意公告与实际减持公告的差别。"
        "风险" -> "若涉及立案/问询/退市风险，属客观负面事项，需核查一手公告全文与公司说明，控制仓位与避免博弈。"
        "重组" -> "若涉及重大资产重组，需以交易所披露方案为准；复牌后波动放大，注意方案不确定性与审核进度。"
        "政策" -> "若为产业政策/监管变化，判断受益或受压链条，结合个股业务敞口验证；避免仅凭标题交易。"
        "业绩" -> "若涉及业绩预告/定期报告，关注是否超预期及现金流质量；以法定披露原文为准。"
        "回购增持" -> "回购增持通常为产业端信心信号，需核查金额上限、执行进度与资金来源。"
        else -> "属市场资讯，作为环境背景参考；具体影响需结合你的持仓敞口与一手信息判断。"
    }
    return "$link$body（规则研判 · 决策参考，请以巨潮/交易所一手原文核查）"
}
