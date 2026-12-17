package com.workbuddy.ashare.monitor.core.model

/**
 * 持仓个股 —— 首页「持仓体检」相关模型。
 * 数据分层严格遵守一手源原则：
 *  - 行情/公告：来自交易所或法定披露平台（实时一手，标注来源与时间戳）
 *  - 政策/事件影响、产业链筛选：来自内置结构化规则库的「推演」，明确标注非实时新闻抓取
 */

/** 持仓项（截图 OCR 或手动录入）。 */
data class Holding(
    val code: String = "",
    val name: String = "",
    val qty: Double = 0.0,
    val cost: Double = 0.0,
    val source: String = "manual",   // ocr / manual
    val addedAt: String = ""
)

/** 单只持仓的实时行情（一手）。status: ok / missing / error。 */
data class HoldingQuote(
    val code: String = "",
    val name: String = "",
    val price: Double = 0.0,
    val changePct: Double = 0.0,
    val prevClose: Double = 0.0,
    val market: String = "",          // SH / SZ
    val status: String = "missing",   // ok / missing / error
    val note: String = "",            // 缺失原因说明
    val source: String = "",
    val asOf: String = ""
) {
    val isUp: Boolean get() = changePct >= 0
    val changeAmount: Double get() = price - prevClose
}

/** 重大变动 / 法定公告。 */
data class CompanyNotice(
    val code: String = "",
    val title: String = "",
    val time: String = "",
    val category: String = "",
    val url: String = ""
) {
    /** 影响倾向（按公告类别给确定方向）。 */
    fun impactHint(): String = when {
        title.contains("业绩预增") || title.contains("中标") || title.contains("增持") || title.contains("回购") -> "正面"
        title.contains("业绩预减") || title.contains("亏损") || title.contains("减持") ||
            title.contains("风险") || title.contains("立案") || title.contains("问询") -> "负面"
        title.contains("重组") || title.contains("收购") || title.contains("重大资产") -> "正面"
        title.contains("分红") || title.contains("权益分派") -> "正面"
        else -> "中性"
    }
}

/** 政策事件类型（内置规则库）。 */
data class PolicyRule(
    val key: String,
    val name: String,
    val category: String,
    val keywords: List<String>,
    val transmission: List<String>,   // 传导链条
    val positive: List<String>,       // 正面影响方向/环节
    val negative: List<String>,       // 负面影响方向/环节
    val shortTerm: String,            // 短期影响
    val longTerm: String,             // 中长期影响
    val expectationGap: String,       // 预期差关注点
    val strategy: String              // 操作策略（含参与者/心理/手法/硬性规则）
)

/** 政策对持仓的影响分析结果。 */
data class ImpactAnalysis(
    val holdingCode: String,
    val holdingName: String,
    val policyName: String,
    val direction: String,            // 正面 / 负面 / 分化 / 中性待核查
    val relatedTags: List<String>,    // 命中的关联项
    val paths: List<String>,
    val positiveNotes: List<String>,
    val negativeNotes: List<String>,
    val shortTerm: String,
    val longTerm: String,
    val expectationGap: String,
    val strategy: String,
    val linkBasis: String = "",   // 关联依据：为何把该事件关联到此持仓（公告/产业链标签/行业）
    val basis: String = "规则框架推演 · 非实时新闻抓取 · 需以一手公告/政策原文核查"
)

/** 产业链关键环节。lens: 卡脖子 / 利润池 / 资源占位 / 国产替代 / 景气传导。 */
data class ChainLink(
    val chain: String,
    val link: String,
    val lens: String,
    val whyKey: String,
    val verify: String,               // 验证/观察指标
    val relatedCodes: List<String> = emptyList()  // 示例关联（静态样本，非实时归类）
)
