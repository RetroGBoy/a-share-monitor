package com.workbuddy.ashare.monitor.domain.analysis

import com.workbuddy.ashare.monitor.core.model.FeedItem
import com.workbuddy.ashare.monitor.core.network.DynamicFeedApi

/**
 * 确定性方向决策引擎（纯逻辑，无 Android/网络依赖）。
 *
 * 设计目标（按用户要求）：
 *  - 不再输出「中性 / 待核查 / 条件句」这类模糊结论，而是对每条事件给出**确定方向**：
 *    正面 / 负面 / 分化，并给出主导理由。
 *  - 先做**信源核实分级**：一手法定披露（巨潮/交易所/监管）可信度最高，权威媒体次之，一般资讯再次；
 *    展示时标注信源等级，让用户知道依据的分量（这不等于方向模糊）。
 *  - 覆盖**海内外**：识别海外事件（美联储/非农/关税/地缘/海外大厂 capex 等）及其对 A 股的传导。
 *  - 围绕**业务 / 行业 / 供应链 / 基本面 / 未来潜在预期重大影响**五个维度逐项判定方向。
 *
 * 立场：方向是「基于规则库 + 信源核实 + 五维打分」的确定性研判，用于提高决策胜率的参考；
 * 仍建议重大决策回到一手原文核对细节，但**不把这句话写成每条的「待核查」结论**。
 */

/** 确定方向（无中性档）。 */
enum class Direction { 正面, 负面, 分化 }

/** 信源核实等级。 */
enum class SourceGrade(val label: String, val score: Int) {
    一手法定披露("一手法定披露", 3),
    权威媒体("权威媒体", 2),
    一般资讯("一般资讯", 1)
}

/** 单一维度判定。 */
data class DimensionVerdict(
    val name: String,       // 业务 / 行业 / 供应链 / 基本面 / 未来预期
    val direction: Direction,
    val reason: String
)

/** 完整研判结论。 */
data class DecisionVerdict(
    val direction: Direction,
    val headline: String,            // 一句确定方向结论
    val region: String,              // 国内 / 海外 / 全球联动
    val grade: SourceGrade,          // 信源核实等级
    val dimensions: List<DimensionVerdict>,
    val dominate: String,            // 主导驱动因素
    val action: String               // 确定性操作倾向
)

/** 信源核实分级：从 source 文本判定。 */
fun gradeSource(source: String): SourceGrade = when {
    // 媒体渠道优先判定，避免"非交易所一手"这类描述被"交易所"字样误判为一手
    source.contains("媒体渠道") || source.contains("新浪财经滚动") -> SourceGrade.一般资讯
    source.contains("巨潮") || source.contains("交易所") || source.contains("上交所") ||
        source.contains("深交所") || source.contains("法定披露") ||
        source.contains("监管") || source.contains("证监会") || source.contains("央行") -> SourceGrade.一手法定披露
    source.contains("权威") || source.contains("新华社") || source.contains("证券时报") ||
        source.contains("上证报") || source.contains("官媒") -> SourceGrade.权威媒体
    else -> SourceGrade.一般资讯
}

/** 海内外识别。 */
fun regionOf(text: String): String {
    val overseas = Regex("美联储|非农|FOMC|鲍威尔|美股|纳斯达克|道琼斯|关税|地缘|俄乌|中东|" +
        "海外|美国|欧盟|日韩|日元|美元|美债|OPEC|原油|英伟达|苹果|特斯拉|台积电|三星") .containsMatchIn(text)
    val domestic = Regex("央行|证监会|国常会|两会|发改委|工信部|财政部|A股|沪指|北向|" +
        "降准|降息|LPR|专项债|国家队|汇金").containsMatchIn(text)
    return when {
        overseas && domestic -> "全球联动"
        overseas -> "海外"
        domestic -> "国内"
        else -> "国内"
    }
}

/** 关键词 -> 方向打分（正面词 +1，负面词 -1）。 */
private val POS_WORDS = listOf(
    "降准", "降息", "宽松", "减税", "补贴", "扶持", "中标", "大单", "订单", "涨价", "提价",
    "增长", "预增", "超预期", "突破", "新高", "增持", "回购", "分红", "国产替代", "国产化",
    "扩产", "投产", "景气", "复苏", "回暖", "放量", "流入", "利好", "批准", "获批", "降价提量"
)
private val NEG_WORDS = listOf(
    "减持", "清仓式", "解禁", "限售", "上市流通", "亏损", "预减", "下滑", "处罚", "立案",
    "问询", "警示", "退市", "爆雷", "违约", "质押", "冻结", "收紧", "加息", "关税", "制裁",
    "出口管制", "限供", "反内卷", "去产能", "产能过剩", "不及预期", "承压", "流出", "风险", "调查"
)

private fun score(text: String): Int {
    var s = 0
    POS_WORDS.forEach { if (text.contains(it)) s++ }
    NEG_WORDS.forEach { if (text.contains(it)) s-- }
    return s
}

private fun dirOf(s: Int): Direction = when {
    s > 0 -> Direction.正面
    s < 0 -> Direction.负面
    else -> Direction.分化
}

/**
 * 公开方向净分（供重要性/反常识引擎判定"强证据"用，避免重复词表）。
 * 正=偏多，负=偏空，绝对值越大方向证据越强；|score|>=2 且一手信源视为强证据。
 */
fun directionScore(text: String): Int = score(text)

/**
 * 五维影响判定：围绕业务/行业/供应链/基本面/未来预期，结合关键词给出确定方向。
 */
fun judgeDimensions(text: String, region: String): List<DimensionVerdict> {
    // 五维严格独立：每个维度只用本维度专属关键词的净分判定，不再用全局 score 打底。
    // 这样可呈现真实张力（如"营收增长〔业务正〕但毛利率下滑〔基本面负〕"），
    // 也避免"同一利好词被五个维度重复计分"的维度幻觉。本维度无证据 → 分化（信息不足）。
    // 业务：订单/中标/产品/销量相关
    val bizS = kwDelta(text, listOf("订单", "中标", "销量", "客户", "产品", "营收", "业务", "大单"), listOf("亏损", "退单", "减产", "订单下滑"))
    // 行业：政策/景气/供需
    val indS = kwDelta(text, listOf("景气", "政策", "扶持", "需求", "复苏", "国产替代", "回暖"), listOf("产能过剩", "去产能", "反内卷", "监管", "收紧"))
    // 供应链：上游下游/卡脖子/价格
    val supS = kwDelta(text, listOf("国产替代", "卡脖子", "供货", "涨价", "紧缺", "扩产", "投产"), listOf("断供", "制裁", "出口管制", "成本上升", "限供"))
    // 基本面：业绩/财务
    val funS = kwDelta(text, listOf("预增", "增长", "盈利", "毛利改善", "净利润", "业绩预增"), listOf("预减", "亏损", "减值", "负债", "现金流恶化", "毛利率下滑", "业绩下滑"))
    // 未来预期：想象力/政策预期/资本开支
    val expS = kwDelta(text, listOf("规划", "预期", "渗透率", "capex", "资本开支", "新品", "技术突破", "碳中和"), listOf("退坡", "透支", "见顶", "放缓"))

    val regionNote = when (region) {
        "海外" -> "（海外事件，经汇率/外资风险偏好传导至 A 股）"
        "全球联动" -> "（海内外共振，弹性放大）"
        else -> ""
    }
    fun tail(s: Int, pos: String, neg: String) =
        if (s > 0) pos else if (s < 0) neg else "缺乏本维度方向证据"
    return listOf(
        DimensionVerdict("业务", dirOf(bizS), "订单/产品与营收端${tail(bizS, "改善", "承压")}$regionNote"),
        DimensionVerdict("行业", dirOf(indS), "行业景气与政策${tail(indS, "向上", "向下")}$regionNote"),
        DimensionVerdict("供应链", dirOf(supS), "供需与国产化环节${tail(supS, "受益", "受扰动")}$regionNote"),
        DimensionVerdict("基本面", dirOf(funS), "业绩与财务质量${tail(funS, "增强", "走弱")}$regionNote"),
        DimensionVerdict("未来预期", dirOf(expS), "中期想象空间${tail(expS, "打开", "收敛")}$regionNote")
    )
}

private fun kwDelta(text: String, pos: List<String>, neg: List<String>): Int {
    var d = 0
    pos.forEach { if (text.contains(it)) d++ }
    neg.forEach { if (text.contains(it)) d-- }
    return d
}

/**
 * 对一条动态资讯做确定性研判。
 */
fun decide(item: FeedItem): DecisionVerdict {
    val text = item.title + " " + item.category
    val region = regionOf(text)
    val grade = gradeSource(item.source)
    val dims = judgeDimensions(text, region)
    val s = score(text)
    val strongEvidence = kotlin.math.abs(s) >= 2
    val direction = when {
        s > 0 -> Direction.正面
        s < 0 -> Direction.负面
        else -> {
            // 零方向证据时不伪造极性：按五维多数方向定调，完全打平则判「分化」。
            // 「分化」是三档确定方向之一（非"中性/待核查"），如实表达"缺乏单边证据"。
            val pos = dims.count { it.direction == Direction.正面 }
            val neg = dims.count { it.direction == Direction.负面 }
            when {
                pos > neg -> Direction.正面
                neg > pos -> Direction.负面
                else -> Direction.分化
            }
        }
    }
    val posDim = dims.filter { it.direction == Direction.正面 }
    val negDim = dims.filter { it.direction == Direction.负面 }
    val dominate = when (direction) {
        Direction.正面 -> "主导驱动：${(posDim.ifEmpty { dims }).joinToString("、") { it.name }} 维度改善"
        Direction.负面 -> "主导驱动：${(negDim.ifEmpty { dims }).joinToString("、") { it.name }} 维度走弱"
        Direction.分化 -> "多空因素交织，业务与供应链方向不一致"
    }
    // 确定性措辞需同时满足：一手法定披露 + 强方向证据（|score|>=2）。
    // 一般资讯、弱证据一律降为"倾向"措辞，杜绝用算法制造不存在的确定性。
    val canStateCertainty = grade == SourceGrade.一手法定披露 && strongEvidence
    val headline = when (direction) {
        Direction.正面 -> "方向：正面 —— 该事件对相关持仓构成${if (canStateCertainty) "确定性较高的正向催化" else "偏正向驱动（倾向，非定论）"}"
        Direction.负面 -> "方向：负面 —— 该事件对相关持仓构成${if (canStateCertainty) "确定性较高的负向压制" else "偏负向风险（倾向，非定论）"}"
        Direction.分化 -> "方向：分化 —— 缺乏单边方向证据，对不同环节影响相反，需区分敞口"
    }
    val action = when (direction) {
        Direction.正面 -> "策略：持有或逢低加仓受益环节，跟踪量能是否确认（放量上攻则强化）"
        Direction.负面 -> "策略：降低相关持仓敞口、设止损，反弹逢高减仓，避免博弈利空"
        Direction.分化 -> "策略：聚焦受益环节、回避受压环节，控制单票仓位"
    }
    return DecisionVerdict(direction, headline, region, grade, dims, dominate, action)
}

/** 供无 FeedItem 场景（如公告标题/关键词文本）调用的便捷函数。 */
fun decideText(title: String, source: String = DynamicFeedApi.SOURCE_CNINFO, category: String = ""): DecisionVerdict =
    decide(FeedItem(title = title, time = "", source = source, category = category))
