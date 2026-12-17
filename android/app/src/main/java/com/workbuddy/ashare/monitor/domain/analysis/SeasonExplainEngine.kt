package com.workbuddy.ashare.monitor.domain.analysis

/**
 * 季节窗口专业解读引擎（纯逻辑）。
 *
 * 为每个季节窗口补充三类结构化解读，供「点击月份 / 季节窗口详解」展示：
 *  1) 专业名词 / 事件解读：把窗口里的术语（如排名博弈、商誉减值、春季躁动）翻译成白话与机制；
 *  2) 行业术语指标关联影响：这些术语对应哪些可观测指标、影响哪些行业；
 *  3) 预期影响判断：给出确定方向（正面/负面/分化）与理由，不留中性待核查。
 *
 * 数据来自内置结构化知识库（规则归纳），是对窗口规律的解读，不是实时新闻。
 */

/** 单条术语解读。 */
data class TermExplain(
    val term: String,
    val plain: String,          // 白话/机制解读
    val indicators: String,     // 行业术语与关联指标
    val affected: String,       // 影响的行业/环节
    val expectation: Direction, // 对预期的影响方向
    val expectationNote: String // 预期影响理由
)

/** 术语知识库。.key 用小写包含匹配。 */
private val TERM_LIBRARY: List<TermExplain> = listOf(
    TermExplain("排名博弈 / 年终排名 / 排名截止 / 年终账",
        "公募按自然年考核排名，12/31 为事实截止日。排名靠前者锁定收益降波动，靠后者集中博弈低估值或催化板块，制造结构性分化。",
        "基金净值排名、重仓股集中度、成交额放大、波动率",
        "重仓白马、低估值蓝筹、题材小票（分化）", Direction.分化,
        "利好排名靠前重仓股的防御性，压制高位抱团股的继续上行预期"),
    TermExplain("获利了结 / 一月挖坑",
        "跨年后抱团资金失去排名约束，前期强势板块遭兑现，1 月常见回落，历史上证 1 月上涨概率接近五成。",
        "年初涨跌幅、北向净流入、强势股补跌幅度",
        "上年强势赛道、高估值成长（承压）；高股息（相对占优）", Direction.负面,
        "压制高位抱团品种的开年预期，资金转向防御"),
    TermExplain("业绩预告 / 商誉减值 / 排雷",
        "净利为负、扭亏、同比增减 50% 以上等须在 1/31 前预告；未预告公司不排除地雷，商誉减值是常见利空来源。",
        "预告类型、净利变动区间、商誉占净资产比、审计意见",
        "高商誉题材股（承压）、业绩确定白马（占优）、高股息（避险）", Direction.负面,
        "地雷集中释放压制小盘题材预期，确定性溢价抬升"),
    TermExplain("春季躁动",
        "春节后到两会前，流动性季节性宽松、风险偏好回升，常有普涨或结构性行情；往往由题材与成长领涨。",
        "社融/信贷开门红、DR007、两融余额、涨停家数",
        "成长、题材、券商、科技（受益）", Direction.正面,
        "流动性宽松预期抬升成长与题材的风险偏好"),
    TermExplain("躁动主升 / 领涨线",
        "春季躁动进入主升段，市场形成清晰的领涨主线（如科技成长或政策主题），赚钱效应扩散、成交放大。",
        "主线板块涨幅、成交额、涨停家数、两融余额",
        "领涨主线、成长、题材（受益）；滞涨板块（相对跑输）", Direction.正面,
        "主线赚钱效应强化风险偏好，但也需警惕高位放量滞涨后的切换"),
    TermExplain("两会 / 政策定调",
        "全国两会审议政府工作报告，财政赤字率、专项债、产业扶持等表述是全年主题主线的关键线索。",
        "政府工作报告关键词、赤字率、专项债额度、产业新增表述",
        "政策受益产业、基建、新质生产力（受益）；利好兑现后回落风险", Direction.分化,
        "新增表述利好相关主题预期，但需防'利好兑现'后的回落"),
    TermExplain("年报 / 业绩决断",
        "4 月底为年报法定截止，业绩不及预期、审计非标意见、大额减值集中释放，是'业绩地雷'高发期。",
        "营收/净利增速、毛利率、经营现金流、审计意见",
        "业绩变脸股（承压）、业绩兑现成长（占优）", Direction.分化,
        "兑现者预期抬升、变脸者预期下修，分化加剧"),
    TermExplain("业绩真空 / 政策落地",
        "5 月年报一季报披露完毕，进入业绩验证空窗，行情由政策与主题驱动，缺乏业绩指引时波动加大。",
        "政策落地节奏、题材持续性、成交量",
        "政策主题、事件驱动板块（受益）；无业绩支撑题材（波动）", Direction.分化,
        "政策预期主导，缺乏业绩锚使主题行情持续性下降"),
    TermExplain("年中考核 / 资金面拐点",
        "6 月末为半年末资金考核与基金排名节点，资金面季节性收紧后往往在季末后转松，是重要的流动性拐点。",
        "DR007 / SHIBOR、央行公开市场操作、两融、基金排名",
        "高股息防御（季末占优）、成长（季末后转松受益）", Direction.分化,
        "季末前流动性偏紧压制成长预期，季末后转松修复"),
    TermExplain("中报预告 / 中报密集",
        "7 月中报预告、8 月中报密集披露，是景气度验证的关键窗口，业绩超预期行业获得重估。",
        "净利增速、毛利率、环比、行业景气指标",
        "景气兑现行业（受益）、业绩证伪题材（承压）", Direction.分化,
        "景气兑现抬升相关行业预期，证伪者预期下修"),
    TermExplain("季末调仓 / 旺季验证",
        "9 月季末机构调仓叠加传统旺季，需求端数据（销量、开工）验证景气，旺季不旺易引发预期反转。",
        "PMI、社零、销量、开工率、价格",
        "旺季兑现行业（受益）、旺季不旺行业（承压）", Direction.分化,
        "旺季数据决定预期方向，验证不及预期则反转"),
    TermExplain("三季报 / 政策窗口",
        "10 月三季报披露，校准全年盈利预测；同时是重要政策会议窗口，政策与业绩双主线。",
        "累计增速、单季环比、政策会议定调",
        "业绩超预期行业、政策受益主线（受益）", Direction.正面,
        "三季报与政策共振，抬升全年盈利与主题预期"),
    TermExplain("中央经济工作会议",
        "12 月中旬定调次年经济政策，通稿新增表述与政策排序是次年配置主线的重要线索。",
        "通稿新增表述、政策排序、产业指向",
        "政策主线相关产业（受益）、跨年行情（联动）", Direction.正面,
        "明确次年主线，抬升相关产业跨年预期")
)

private val TERM_KEYS = listOf(
    "排名博弈", "年终排名", "排名截止", "年终账", "排名", "获利了结", "一月挖坑", "业绩预告", "商誉减值", "排雷",
    "春季躁动", "躁动主升", "领涨线", "两会", "业绩决断", "年报", "业绩真空", "政策落地", "年中考核",
    "资金面拐点", "中报预告", "中报密集", "季末调仓", "旺季验证", "三季报", "政策窗口", "中央经济工作会议"
)

/** 从窗口标题/flow/nodes 文本中匹配术语，返回解读列表（最多 limit 条）。 */
fun explainWindow(title: String, flow: List<String>, nodes: List<String>, limit: Int = 4): List<TermExplain> {
    val text = (listOf(title) + flow + nodes).joinToString(" ")
    val out = TERM_LIBRARY.filter { t ->
        TERM_KEYS.any { k -> text.contains(k) } && normalizedHit(text, t.term)
    }
    // 若无精确命中，按月份关键词给通用解读（保证每个月份都有内容）
    val chosen = if (out.isNotEmpty()) out else listOf(TERM_LIBRARY.first { it.term.contains("春季躁动") })
    return chosen.take(limit)
}

private fun normalizedHit(text: String, term: String): Boolean {
    // 术语形如 "排名博弈 / 年终排名"，拆成别名逐一匹配
    return term.split("/").map { it.trim() }.any { part ->
        part.length >= 2 && text.contains(part)
    }
}

/** 对窗口整体给出预期影响判断（确定方向）：基于命中术语的方向多数决。 */
fun windowExpectation(explain: List<TermExplain>): Pair<Direction, String> {
    if (explain.isEmpty()) return Direction.分化 to "按历史规律归纳，方向以结构性分化为主"
    val pos = explain.count { it.expectation == Direction.正面 }
    val neg = explain.count { it.expectation == Direction.负面 }
    val dir = when {
        pos > neg -> Direction.正面
        neg > pos -> Direction.负面
        else -> Direction.分化
    }
    return dir to explain.joinToString("；") { "${it.term}：${it.expectationNote}" }
}
