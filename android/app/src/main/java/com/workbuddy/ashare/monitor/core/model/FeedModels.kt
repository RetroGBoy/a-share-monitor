package com.workbuddy.ashare.monitor.core.model

/**
 * 动态资讯条目：新闻/公告统一模型。
 * 立场：title/time/source 均为真实抓取数据；研判字段由规则推演生成，标注为决策参考。
 */
data class FeedItem(
    val title: String,
    val time: String,        // 显示时间 yyyy-MM-dd 或 yyyy-MM-dd HH:mm
    val ts: Long = 0,        // Unix 秒，用于归月/排序
    val source: String,      // 来源标注：新浪财经滚动 / 巨潮资讯法定披露
    val url: String = "",
    val category: String = "资讯",  // 政策/减持/解禁/风险/业绩/重组/其他
    val code: String = "",   // 关联个股代码（公告有，新闻无）
    val name: String = "",   // 关联个股名称
    val linked: Boolean = false  // 是否与持仓关联（由研判引擎填）
)

/** 月度重大事项聚合（按 yyyy-MM 分组，组内置顶风险等级）。 */
data class MonthlyEvent(
    val month: String,       // yyyy-MM
    val items: List<FeedItem>
)
