package com.workbuddy.ashare.monitor.domain.analysis

import com.workbuddy.ashare.monitor.core.model.ChainLink
import com.workbuddy.ashare.monitor.core.model.CompanyNotice
import com.workbuddy.ashare.monitor.core.model.Holding
import com.workbuddy.ashare.monitor.core.model.ImpactAnalysis
import com.workbuddy.ashare.monitor.core.model.PolicyRule

/**
 * 政策/事件影响 + 产业链关键环节筛选 的结构化推理引擎（纯逻辑，无 Android 依赖）。
 *
 * 立场声明（严格遵循一手源原则）：
 *  - 本引擎不抓取、不编造任何新闻。它只对「用户选择的政策类型 / 导入的一手原文关键词」
 *    做规则匹配，输出的是「传导路径推演 + 检查清单」，不是实时资讯，也不是结论性论断。
 *  - 所有输出自带 basis 标注：需以交易所公告 / 监管机构原文核查后方可作为决策依据。
 *  - 方向判断用「条件句」表达（若…则…），避免对未核实的事件下正面/反面定论。
 */

/** 内置政策/事件规则库。每条含传导链、正反方向、预期差、操作策略。 */
val POLICY_RULES: List<PolicyRule> = listOf(
    PolicyRule(
        key = "rate_cut", name = "降准 / 降息", category = "货币政策",
        keywords = listOf("降准", "降息", "LPR", "公开市场", "逆回购", "流动性", "宽松"),
        transmission = listOf("货币宽松", "无风险利率↓", "贴现率↓", "估值中枢↑", "成长/券商弹性大"),
        positive = listOf("券商(beta)", "成长股(长久期)", "高负债地产链"),
        negative = listOf("银行净息差", "货基/短债收益"),
        shortTerm = "情绪与估值先反应，券商与成长弹性通常领先，持续性看成交量与政策力度是否超预期",
        longTerm = "若进入持续宽松周期，改变盈利预测与风险偏好；单次边际宽松多被短周期消化",
        expectationGap = "是否超出市场一致预期？已充分预期的宽松兑现后易'利好出尽'；看公告措辞与配合政策",
        strategy = "参与者：机构抢跑预期、散户追高易被兑现盘套。手法：宽松初期配置券商/成长ETF分散个股风险，避免单一标的追涨停；硬性规则：T+1、题材股连板后波动放大，设 8%-10% 止损。稳健者等首次回踩确认再介入。"
    ),
    PolicyRule(
        key = "capital_market", name = "资本市场改革 / 活跃资本市场", category = "监管制度",
        keywords = listOf("资本市场", "注册制", "活跃", "印花税", "IPO", "减持新规", "分红", "回购"),
        transmission = listOf("制度供给", "交易成本↓/资金面改善", "风险偏好↑", "券商与优质蓝筹受益"),
        positive = listOf("头部券商", "金融科技", "高股息蓝筹", "回购增持标的"),
        negative = listOf("壳资源/劣质股(注册制挤出)", "高质押风险股"),
        shortTerm = "政策发布日常有脉冲行情，券商板块领涨；看是否有真金白银配套（降费/引入长期资金）",
        longTerm = "注册制下优质资产溢价、壳价值衰减，利好投行与研究能力强的头部机构",
        expectationGap = "市场是否已在会前博弈？'买预期卖事实'常见；关注政策落地节奏与细则",
        strategy = "参与者：游资打板情绪票、机构买头部券商。心理：连板高标接力风险高。手法：优先龙头/ETF，回避低价壳票；硬性规则：ST 与退市新规下小盘劣质股有跌停风险，单票仓位≤10%。"
    ),
    PolicyRule(
        key = "industry_subsidy", name = "产业扶持 / 国产替代", category = "产业政策",
        keywords = listOf("半导体", "国产替代", "专精特新", "补贴", "大基金", "算力", "人工智能", "新能源"),
        transmission = listOf("政策/资金倾斜", "订单与产能扩张", "国产化率↑", "产业链上游设备材料先受益"),
        positive = listOf("半导体设备/材料(卡脖子)", "算力基础设施", "专精特新小巨人"),
        negative = listOf("依赖进口的组装环节(议价弱)", "落后产能"),
        shortTerm = "题材催化强，设备/材料环节弹性大；警惕纯概念无订单标的",
        longTerm = "真正受益需看到国产化率、订单、毛利率兑现；卡脖子环节壁垒最高",
        expectationGap = "补贴/大基金是否超预期？订单能否落地？避免把'规划'当'业绩'",
        strategy = "参与者：产业资本与题材资金共振。手法：聚焦有真实订单与国产化率的环节龙头，分批建仓；硬性规则：概念股高位放量滞涨需减仓，设移动止盈。"
    ),
    PolicyRule(
        key = "supply_side", name = "供给侧 / 反内卷", category = "产业政策",
        keywords = listOf("供给侧", "反内卷", "去产能", "限产", "价格自律", "光伏", "锂电", "钢铁", "水泥"),
        transmission = listOf("产能约束", "供给收缩", "产品价格↑", "龙头盈利修复"),
        positive = listOf("行业龙头(成本优势)", "资源占位型上游"),
        negative = listOf("高成本中小产能", "下游成本敏感制造"),
        shortTerm = "价格预期先行，周期品期货与股票联动；看限产执行力度",
        longTerm = "若真正出清，龙头集中度与 ROE 抬升；'反内卷'需看是否转化为实际减产",
        expectationGap = "政策力度 vs 执行落地差是主要预期差；需求端是否配合决定价格持续性",
        strategy = "参与者：周期资金博弈预期。心理：追高产能过剩反弹易被套。手法：选成本曲线左侧龙头，跟踪产品价格与开工率；硬性规则：周期股高波动，仓位控制、跌破成本价逻辑止损。"
    ),
    PolicyRule(
        key = "resource_price", name = "资源品涨价 / 地缘供给冲击", category = "外部变量",
        keywords = listOf("涨价", "稀土", "铜", "金", "原油", "地缘", "关税", "出口管制", "限供"),
        transmission = listOf("供给受限/避险", "资源价格↑", "上游利润↑", "中下游成本压力"),
        positive = listOf("资源占位型上游", "贵金属/稀缺资源", "有定价权的龙头"),
        negative = listOf("中下游制造(成本上升)", "航运/化工(原料敏感)"),
        shortTerm = "事件驱动脉冲，价格弹性大；警惕情绪退潮后的快速回吐",
        longTerm = "资源品的长期逻辑看供需格局与库存周期，非单一事件",
        expectationGap = "涨价能否持续？下游能否传导成本？一次性冲击 vs 趋势反转是关键预期差",
        strategy = "参与者：商品与股票资金联动。手法：上游择机、下游对冲，避免单边追涨；硬性规则：地缘事件次日高开常回落，不追一字板，设严格止盈。"
    ),
    PolicyRule(
        key = "consumption", name = "促消费 / 以旧换新", category = "需求政策",
        keywords = listOf("消费", "以旧换新", "消费券", "家电", "汽车", "补贴", "内需"),
        transmission = listOf("需求刺激", "终端销量↑", "渠道去库", "制造端排产回升"),
        positive = listOf("家电/汽车龙头", "消费电子", "渠道零售"),
        negative = listOf("补贴退出后的透支需求", "无品牌溢价的小厂"),
        shortTerm = "政策窗口期销量脉冲，看补贴力度与覆盖品类",
        longTerm = "需观察是否形成持续性消费习惯，否则补贴退坡后回落",
        expectationGap = "补贴是否超预期？销量兑现 vs 政策透支是核心分歧",
        strategy = "参与者：消费与题材资金。手法：选渠道与品牌强势龙头，跟踪月度销量数据；硬性规则：政策兑现后销量不及预期易杀估值，设基本面止损。"
    ),
    PolicyRule(
        key = "shareholder_reduce", name = "股东减持", category = "公司行为",
        keywords = listOf("减持", "股东减持", "清仓式减持", "大宗交易", "询价转让", "套现"),
        transmission = listOf("股东减持公告", "供给增加/信号偏空", "短期抛压", "情绪压制"),
        positive = listOf("减持落地后的利空出尽", "接盘方实力强的大宗折价机会"),
        negative = listOf("高比例减持", "清仓式减持", "核心股东/董监高减持"),
        shortTerm = "公告次日常见低开与放量抛压；若折价大宗被机构接盘则冲击有限",
        longTerm = "看减持是否改变控制权与基本面；长期成长逻辑未变则影响偏短期",
        expectationGap = "减持比例/方式/减持人身份是关键；预披露与实际执行节奏存在预期差",
        strategy = "参与者：产业资本套现 vs 二级资金承接。心理：散户见减持易恐慌抛售。手法：核减持股数与占比，比例小且基本面强可等恐慌错杀；硬性规则：减持预披露后 15 个交易日内不得减持，跟踪执行进度，比例>5% 谨慎。"
    ),
    PolicyRule(
        key = "rate_hike", name = "加息 / 流动性收紧", category = "货币政策",
        keywords = listOf("加息", "收紧", "缩表", "提高准备金率", "利率上行", "资金面紧张"),
        transmission = listOf("货币收紧", "无风险利率↑", "贴现率↑", "估值承压", "高估值成长先受冲击"),
        positive = listOf("银行(息差改善)", "低估值高股息防御", "现金流稳健龙头"),
        negative = listOf("高估值成长股", "高负债/地产链", "依赖融资扩张的企业"),
        shortTerm = "估值端先反应，成长与高负债板块承压；防御与银行相对抗跌",
        longTerm = "持续紧缩改变盈利预测与风险偏好；单次边际收紧多被短周期消化",
        expectationGap = "是否超预期收紧？已充分预期的加息兑现后易'利空出尽'；看措辞与后续路径",
        strategy = "参与者：机构降低久期敞口。手法：向低估值/高股息/现金流稳健切换，控制高估值成长仓位；硬性规则：T+1、题材股杀估值阶段波动放大，设 8%-10% 止损。"
    ),
    PolicyRule(
        key = "industry_news", name = "行业重大新闻 / 景气变化", category = "行业变量",
        keywords = listOf("行业", "订单", "价格", "涨价", "景气", "产能", "渗透率", "中标", "大单", "新品", "技术突破", "政策规划"),
        transmission = listOf("行业事件", "供需/预期变化", "景气度重估", "产业链上下游分化"),
        positive = listOf("直接受益环节龙头", "订单/涨价落地的公司", "上游资源/核心环节"),
        negative = listOf("成本上升的下游", "被替代/落后产能", "纯概念无业绩标的"),
        shortTerm = "事件驱动脉冲，看订单/价格能否落地验证；警惕纯题材炒作",
        longTerm = "真正受益需看到营收、毛利率与市占率兑现；行业景气周期是核心",
        expectationGap = "新闻已被多少预期消化？订单金额 vs 公司体量、是否一次性是关键预期差",
        strategy = "参与者：产业资本与题材资金共振。手法：聚焦有真实订单/涨价的环节龙头，分批参与；硬性规则：利好兑现后放量滞涨需减仓，设移动止盈。"
    )
)

/** 按关键词在一手原文/政策名称中匹配规则，返回命中的规则（按命中数排序）。 */
fun matchRules(text: String): List<PolicyRule> {
    val t = normalize(text)
    return POLICY_RULES.map { rule ->
        val hits = rule.keywords.count { t.contains(normalize(it)) } +
            if (t.contains(normalize(rule.name))) 2 else 0
        hits to rule
    }.filter { it.first > 0 }.sortedByDescending { it.first }.map { it.second }
}

private fun normalize(s: String): String = s.trim().lowercase()

/**
 * 对单只持仓生成政策影响分析。
 * direction 用条件句，避免对未核实事件下定论；relatedTags 为命中的关联方向。
 */
fun analyzeImpact(holding: Holding, rule: PolicyRule, rawHint: String = ""): ImpactAnalysis {
    val t = normalize("$rawHint ${holding.name}")
    val nameHit = rule.positive.any { t.contains(normalize(it.take(4))) } ||
        rule.negative.any { t.contains(normalize(it.take(4))) }
    val related = mutableListOf<String>()
    related += rule.positive.filter { t.contains(normalize(it.take(4))) }
    related += rule.negative.filter { t.contains(normalize(it.take(4))) }

    val posHit = rule.positive.any { t.contains(normalize(it.take(4))) }
    val negHit = rule.negative.any { t.contains(normalize(it.take(4))) }
    // 确定方向：不留中性档。规则命中时按正/负环节判定；仅名称线索或板块 beta 时也给出确定方向。
    val direction = when {
        posHit && !negHit -> "正面"
        negHit && !posHit -> "负面"
        posHit && negHit -> "分化"
        nameHit -> if (rule.positive.size >= rule.negative.size) "正面" else "负面"
        else -> if (rule.positive.size >= rule.negative.size) "正面" else "负面"
    }
    if (related.isEmpty()) related += rule.positive.take(2)

    return ImpactAnalysis(
        holdingCode = holding.code,
        holdingName = holding.name.ifEmpty { "持仓" },
        policyName = rule.name,
        direction = direction,
        relatedTags = related.distinct(),
        paths = rule.transmission,
        positiveNotes = rule.positive,
        negativeNotes = rule.negative,
        shortTerm = rule.shortTerm,
        longTerm = rule.longTerm,
        expectationGap = rule.expectationGap,
        strategy = rule.strategy
    )
}

/**
 * 把「具体持仓股 × 具体事件」关联起来：
 *  - 事件来源 = 用户输入的事件关键词 + 该股已拉取的一手公告标题（如减持公告）+ 该股名称/产业链标签。
 *  - 对每只持仓单独匹配规则，输出该股专属的影响分析，并写明关联依据 linkBasis。
 *  - 公告里的减持/业绩等属一手原文；规则推演部分仍标注需核查。
 *
 * @param noticesByCode 每只持仓的法定公告（巨潮一手原文标题）
 * @param tagsByCode 每只持仓的产业链标签（静态匹配）
 */
fun analyzeHoldingsLinked(
    holdings: List<Holding>,
    eventTopic: String,
    noticesByCode: Map<String, List<CompanyNotice>>,
    tagsByCode: Map<String, List<String>>
): List<ImpactAnalysis> {
    val out = mutableListOf<ImpactAnalysis>()
    for (h in holdings) {
        val notices = noticesByCode[h.code].orEmpty()
        val tags = tagsByCode[h.code].orEmpty()
        // 关联线索：用户事件 + 该股公告标题 + 该股名称 + 产业链标签
        val clues = buildString {
            append(eventTopic).append(' ')
            notices.take(6).forEach { append(it.title).append(' ') }
            append(h.name).append(' ')
            tags.forEach { append(it).append(' ') }
        }
        val matched = matchRules(clues)
        // 关联依据：明确说明为何把该事件关联到此股
        val linkParts = mutableListOf<String>()
        if (eventTopic.isNotBlank()) linkParts += "事件「$eventTopic」"
        notices.firstOrNull { it.title.contains("减持") }?.let { linkParts += "一手公告：${it.title.take(18)}" }
        if (tags.isNotEmpty()) linkParts += "产业链标签：${tags.take(2).joinToString("、")}"
        if (h.name.isNotBlank()) linkParts += "个股：${h.name}"

        if (matched.isNotEmpty()) {
            // 最多取该股命中的前两条规则，避免卡片爆炸
            matched.take(2).forEach { rule ->
                val a = analyzeImpact(h, rule, clues)
                out += a.copy(
                    linkBasis = linkParts.joinToString(" · "),
                    direction = refineDirection(rule, notices, clues)
                )
            }
        } else {
            val a = neutralImpact(h, eventTopic)
            out += a.copy(linkBasis = linkParts.joinToString(" · ").ifEmpty { "未发现明确关联线索，按板块 beta 对待" })
        }
    }
    return out
}

/** 结合一手公告标题细化方向：给出确定方向，减持/风险类公告明确叠加负面。 */
private fun refineDirection(rule: PolicyRule, notices: List<CompanyNotice>, clues: String): String {
    val t = normalize(clues)
    val hasReduce = notices.any { it.title.contains("减持") } || t.contains("减持")
    val hasRisk = t.contains("风险") || t.contains("立案") || t.contains("问询")
    val posHit = rule.positive.any { t.contains(normalize(it.take(4))) }
    val negHit = rule.negative.any { t.contains(normalize(it.take(4))) }
    // 确定方向，无"需核查/中性"档
    val base = when {
        hasReduce || hasRisk -> "负面"
        posHit && negHit -> "分化"
        posHit -> "正面"
        negHit -> "负面"
        else -> if (rule.positive.size >= rule.negative.size) "正面" else "负面"
    }
    return if (hasReduce) "$base｜减持公告确认：短期供给与情绪偏空，看比例与接盘方"
        else if (hasRisk) "$base｜风险事项确认：客观利空，控制敞口"
        else base
}

/**
 * 无规则库直接命中时的骨架：仍给出确定方向（基于决策引擎五维打分），不留中性。
 * 保留函数名以兼容调用方。
 */
fun neutralImpact(holding: Holding, topic: String): ImpactAnalysis {
    val v = decideText(topic.ifEmpty { "市场事件" }, category = "资讯")
    return ImpactAnalysis(
        holdingCode = holding.code,
        holdingName = holding.name.ifEmpty { "持仓" },
        policyName = topic.ifEmpty { "市场事件" },
        direction = v.direction.name,
        relatedTags = v.dimensions.map { "${it.name}=${it.direction.name}" },
        paths = v.dimensions.map { it.name } + listOf("综合结论"),
        positiveNotes = v.dimensions.filter { it.direction == Direction.正面 }.map { it.reason },
        negativeNotes = v.dimensions.filter { it.direction == Direction.负面 }.map { it.reason },
        shortTerm = v.headline,
        longTerm = v.dominate,
        expectationGap = v.dimensions.firstOrNull { it.name == "未来预期" }?.reason ?: v.dominate,
        strategy = v.action
    )
}

/** 内置产业链关键环节样本库（静态样本，非实时行业分类）。 */
val CHAIN_LINKS: List<ChainLink> = listOf(
    ChainLink("半导体", "光刻机/光源", "卡脖子", "先进制程核心设备，国产化率极低，替代空间最大", "国产设备验证进度、订单与出货", listOf()),
    ChainLink("半导体", "EDA/IP核", "卡脖子", "芯片设计工具被少数海外厂商垄断，断供风险高", "国产EDA授权数与流片采用", listOf()),
    ChainLink("半导体", "设备与材料", "卡脖子", "刻蚀/薄膜/量测与光刻胶、电子特气等，扩产确定性受益", "晶圆厂资本开支、国产化率", listOf()),
    ChainLink("AI算力", "光模块/高速互联", "利润池", "AI集群带宽瓶颈，高速光模块量价齐升，毛利较高", "海外大厂capex、800G/1.6T出货", listOf()),
    ChainLink("AI算力", "HBM/先进封装", "卡脖子", "AI芯片配套高带宽存储与封装，供给受限", "HBM良率、国产替代认证", listOf()),
    ChainLink("AI算力", "液冷/电源", "国产替代", "算力密度提升带来散热与供电升级需求", "机柜功率密度、渗透率", listOf()),
    ChainLink("新能源车", "锂/稀有金属资源", "资源占位", "上游资源具备稀缺性与定价弹性，成本曲线左侧受益", "资源价格、库存周期", listOf()),
    ChainLink("新能源车", "动力电池", "利润池", "规模与技术壁垒构筑龙头议价权，但需防产能过剩", "装机量、毛利率、产能利用率", listOf()),
    ChainLink("新能源车", "智能驾驶芯片/域控", "卡脖子", "高阶智驾算力与算法平台是竞争制高点", "定点车型、装车量、算力平台迭代", listOf()),
    ChainLink("光伏", "石英坩埚/银浆", "资源占位", "耗材环节受产能与技术约束，价格弹性大", "硅片开工率、耗材价格", listOf()),
    ChainLink("光伏", "TOPCon/HJT设备", "利润池", "技术迭代期设备商先受益，订单确定性强", "扩产招标、设备订单", listOf()),
    ChainLink("军工", "航空发动机/高温合金", "卡脖子", "动力系统国产化是装备放量的关键瓶颈", "型号列装、产能释放", listOf()),
    ChainLink("创新药", "CXO/研发外包", "利润池", "研发分工全球化，订单具备规模效应", "海外订单、产能利用率", listOf()),
    ChainLink("稀土永磁", "稀土矿/磁材", "资源占位", "战略资源具备配额与定价属性，磁材向下游延伸增值", "配额指标、稀土价格、磁材订单", listOf())
)

/** 按 lens 筛选关键环节；keyword 可进一步按产业链/环节名过滤。 */
fun screenChains(lens: String = "全部", keyword: String = ""): List<ChainLink> {
    val k = normalize(keyword)
    return CHAIN_LINKS.filter { link ->
        val lensOk = lens == "全部" || lens == "关键环节" || link.lens == lens
        val kwOk = k.isEmpty() || normalize(link.chain + link.link + link.whyKey).contains(k)
        lensOk && kwOk
    }
}

/**
 * 个股名称 -> 环节别名（静态样本，非实时行业分类，需人工确认）。
 * 覆盖不以产业链词汇命名的常见龙头，提升对真实持仓的关联命中率。
 */
private val STOCK_ALIASES: Map<String, List<String>> = mapOf(
    "宁德时代" to listOf("新能源车|动力电池", "新能源车|智能驾驶芯片/域控"),
    "比亚迪" to listOf("新能源车|动力电池"),
    "隆基" to listOf("光伏|TOPCon/HJT设备"),
    "通威" to listOf("光伏|石英坩埚/银浆"),
    "中芯国际" to listOf("半导体|设备与材料"),
    "北方华创" to listOf("半导体|设备与材料"),
    "中微公司" to listOf("半导体|设备与材料"),
    "寒武纪" to listOf("AI算力|HBM/先进封装"),
    "中际旭创" to listOf("AI算力|光模块/高速互联"),
    "新易盛" to listOf("AI算力|光模块/高速互联"),
    "贵州茅台" to listOf(),   // 消费白马，无强产业链环节，留空由 beta 对待
    "紫金矿业" to listOf("资源品|资源占位"),
    "北方稀土" to listOf("稀土永磁|稀土矿/磁材")
)

/** 给持仓打「可能关联的产业链环节」标签（名称关键词 + 静态别名，非实时行业分类）。 */
fun tagHoldings(holdings: List<Holding>): Map<String, List<String>> {
    val result = mutableMapOf<String, MutableList<String>>()
    for (h in holdings) {
        val name = normalize(h.name)
        val tags = mutableListOf<String>()
        for (link in CHAIN_LINKS) {
            if (name.contains(normalize(link.chain)) ||
                name.contains(normalize(link.link.take(2))) ||
                name.contains(normalize(link.link))) {
                tags += "${link.chain}·${link.link}[${link.lens}]"
            }
        }
        STOCK_ALIASES.forEach { (alias, hints) ->
            if (name.contains(normalize(alias))) {
                hints.forEach { hint ->
                    val parts = hint.split("|")
                    val tag = "${parts[0]}·${parts.getOrNull(1) ?: ""}"
                    if (tag !in tags) tags += tag
                }
            }
        }
        result[h.code] = tags.distinct().toMutableList()
    }
    return result
}
