package com.workbuddy.ashare.monitor.domain.analysis

import java.util.Calendar

/**
 * 权威节点日历引擎：基于监管机构/交易所/统计部门的公开发布惯例与法定规则推算的
 * 年度关键时间窗口。每个节点标注权威来源、规则依据、市场影响方向与决策参考。
 *
 * 立场：这是「确定性/惯例性时间窗口」的结构化推算，不等于官方逐日公告；
 * 具体日期以交易所/监管机构当期公告为准。不抓取媒体二次加工，不伪造实时数据。
 */

/** 节点类别。 */
enum class NodeCategory { POLICY, MACRO, INSTITUTION, EXCHANGE, GLOBAL }

/** 权威节点。 */
data class AuthorityNode(
    val id: String,
    val category: NodeCategory,
    val title: String,
    val whenText: String,          // 时间窗口（推算）
    val authority: String,         // 权威来源
    val basis: String,             // 推算依据
    val direction: String,         // 影响倾向（条件句）
    val watch: String,             // 关注要点
    val decision: String           // 决策参考
)

/** 计算某月第 n 个星期x。dayOfWeek 用 Calendar.MONDAY..SUNDAY。 */
fun nthWeekday(year: Int, month: Int, dayOfWeek: Int, n: Int): Int {
    val c = Calendar.getInstance().apply {
        clear(); set(year, month - 1, 1); firstDayOfWeek = Calendar.MONDAY
    }
    val diff = (dayOfWeek - c.get(Calendar.DAY_OF_WEEK) + 7) % 7
    return 1 + diff + (n - 1) * 7
}

/** 计算当月最后一个交易日附近的日期（简化为最后 natural day 往前找工作日）。 */
fun lastWeekday(year: Int, month: Int): Int {
    val c = Calendar.getInstance().apply { clear(); set(year, month - 1, 1) }
    val last = c.getActualMaximum(Calendar.DAY_OF_MONTH)
    for (d in last downTo 1) {
        c.set(year, month - 1, d)
        val dow = c.get(Calendar.DAY_OF_WEEK)
        if (dow != Calendar.SATURDAY && dow != Calendar.SUNDAY) return d
    }
    return last
}

/**
 * 生成指定年份的全年权威节点。按发布惯例/法定规则推算，覆盖政策/宏观/机构/交易所/海外。
 */
fun buildAuthorityCalendar(year: Int): List<AuthorityNode> {
    val out = mutableListOf<AuthorityNode>()

    // ===== 交易所规则节点（法定/规则，确定性最高）=====
    for (m in 1..12) {
        val thirdFri = nthWeekday(year, m, Calendar.FRIDAY, 3)
        out += AuthorityNode(
            "ex_fut_$m", NodeCategory.EXCHANGE, "股指期货当月合约交割",
            "${m}月${thirdFri}日（第三个周五）", "中国金融期货交易所",
            "中金所规则：每月第三个周五为股指期货交割日",
            "交割日尾盘波动可能放大（条件句：若持仓集中）",
            "现货尾盘量能、期现价差收敛",
            "规避临近交割的期指移仓冲击；现货不追尾盘异动"
        )
        val fourthWed = nthWeekday(year, m, Calendar.WEDNESDAY, 4)
        out += AuthorityNode(
            "ex_opt_$m", NodeCategory.EXCHANGE, "ETF期权到期日",
            "${m}月${fourthWed}日（第四个周三）", "上海证券交易所",
            "上交所规则：每月第四个周三为ETF期权到期日",
            "标的ETF临近到期波动可能加大（条件句：若持仓量大）",
            "50ETF/300ETF期权持仓量、行权价分布",
            "注意标的ETF尾盘异动；期权卖方留意Gamma风险"
        )
    }
    // 指数季度调样（3/6/9/12月）
    for (m in listOf(3, 6, 9, 12)) {
        out += AuthorityNode(
            "ex_rebal_$m", NodeCategory.EXCHANGE, "沪深指数季度调样生效",
            "${m}月第二个周五后首个交易日", "中证指数公司 / 沪深交易所",
            "指数编制规则：季度定期调整样本",
            "新纳入标的有被动资金流入，剔除标的流出（条件句：若被调入/调出）",
            "调样名单公告、跟踪资金规模",
            "提前关注调样名单，避免在被剔除标的调样日接盘"
        )
    }

    // ===== 宏观 / 金融数据（发布惯例）=====
    val macro = listOf(
        Triple("CPI/PPI", "国家统计局", "每月约9日发布上月数据"),
        Triple("社融/信贷/M2", "中国人民银行", "每月约10-15日发布上月金融数据"),
        Triple("PMI", "国家统计局", "每月末最后一日发布当月PMI"),
        Triple("进出口", "海关总署", "每月约7日发布上月数据"),
        Triple("GDP/经济数据", "国家统计局", "季度中旬发布（1/4/7/10月）")
    )
    macro.forEachIndexed { i, (name, org, basis) ->
        out += AuthorityNode(
            "macro_$i", NodeCategory.MACRO, name, org, org, basis,
            "数据超预期→顺周期/成长受益；不及预期→防御占优（条件句：若与预期背离）",
            "实际值 vs 一致预期、同比/环比",
            "数据公布前控制方向性仓位，公布后按预期差而非绝对值决策"
        )
    }

    // ===== 政策会议窗口（惯例）=====
    out += AuthorityNode(
        "pol_two_sessions", NodeCategory.POLICY, "全国两会", "3月上旬", "中国政府网 / 新华社",
        "惯例：每年3月召开，审议政府工作报告与预算",
        "政策主题催化（条件句：若涉及产业扶持/财政扩张）",
        "政府工作报告关键词、财政赤字率、专项债额度",
        "围绕报告新增表述布局主题，警惕'利好兑现'后的回落"
    )
    out += AuthorityNode(
        "pol_cewc", NodeCategory.POLICY, "中央经济工作会议", "12月中旬", "中国政府网 / 新华社",
        "惯例：每年12月定调次年经济政策",
        "定调次年主线（条件句：若明确产业/财政方向）",
        "会议通稿新增表述、政策排序变化",
        "据此校准次年配置主线，注意跨年行情与政策预期的相互验证"
    )
    for (q in 1..4) {
        out += AuthorityNode(
            "pol_politburo_$q", NodeCategory.POLICY, "中央政治局经济会议",
            "每季末（${q * 3}月）下旬", "中国政府网 / 新华社",
            "惯例：每季度末分析经济形势、部署政策",
            "政策边际变化信号（条件句：若出现新提法）",
            "通稿对经济定调、房地产/资本市场表述",
            "关注措辞边际变化，作为仓位与风格切换的参考"
        )
    }

    // ===== 机构业绩 / 排名结算节点（法定披露 + 行业惯例）=====
    out += AuthorityNode(
        "inst_annual", NodeCategory.INSTITUTION, "年报披露截止", "次年4月30日前", "中国证监会 / 沪深交易所",
        "法定：年报须在会计年度结束后4个月内披露",
        "业绩地雷集中释放期（条件句：若业绩不及预期）",
        "业绩预告修正、审计意见、商誉减值",
        "4月规避业绩变脸标的，披露后再据实评估"
    )
    out += AuthorityNode(
        "inst_preannounce", NodeCategory.INSTITUTION, "一季报业绩预告窗口", "4月上中旬", "沪深交易所",
        "规则：强制预告情形须在规定期限披露",
        "业绩预增/预减催化（条件句：若超预期）",
        "预告类型、净利润变动区间",
        "结合预告与行业景气验证，避免单纯博弈数字"
    )
    out += AuthorityNode(
        "inst_semi", NodeCategory.INSTITUTION, "半年报披露截止", "8月31日前", "中国证监会 / 沪深交易所",
        "法定：半年报须在上半年结束后2个月内披露",
        "中报行情与景气验证（条件句：若业绩兑现）",
        "盈利增速、毛利率、经营现金流",
        "以中报验证景气，回避纯题材无业绩标的"
    )
    out += AuthorityNode(
        "inst_q3", NodeCategory.INSTITUTION, "三季报披露截止", "10月31日前", "中国证监会 / 沪深交易所",
        "法定：三季报须在第三季度结束后1个月内披露",
        "全年业绩前瞻窗口（条件句：若三季报超预期）",
        "累计增速、单季环比",
        "据三季报校准全年盈利预测与估值"
    )
    out += AuthorityNode(
        "inst_fund_rank", NodeCategory.INSTITUTION, "公募基金季度排名结算", "季末最后交易日", "基金合同 / 行业惯例",
        "惯例：季末为基金净值排名与考核结算节点",
        "排名博弈与调仓（条件句：若临近季末）",
        "重仓股异动、成交额放大",
        "警惕季末排名博弈造成的短期价格扭曲"
    )

    // ===== 海外宏观（影响A股风险偏好）=====
    out += AuthorityNode(
        "glb_nonfarm", NodeCategory.GLOBAL, "美国非农就业", "每月第一个周五（北京时间）", "美国劳工统计局(BLS)",
        "惯例：每月第一个周五发布非农",
        "影响美元/降息预期→外资流向（条件句：若显著偏离预期）",
        "新增就业、失业率、时薪增速",
        "非农公布前后留意北向资金与汇率波动"
    )
    out += AuthorityNode(
        "glb_fomc", NodeCategory.GLOBAL, "美联储议息会议(FOMC)", "约每6周一次", "美联储(Fed)",
        "惯例：每年8次议息会议",
        "影响全球流动性预期（条件句：若政策转向）",
        "点阵图、鲍威尔措辞、利率决议",
        "议息落地前后控制成长股仓位，关注汇率与外资"
    )

    return out.sortedBy { monthOrder(it.whenText) }
}

/** 从时间文本中粗略提取排序月份（用于按年度顺序展示）。 */
private fun monthOrder(text: String): Int {
    val m = Regex("(\\d{1,2})月").find(text)?.groupValues?.get(1)?.toIntOrNull()
    return m ?: when {
        text.contains("每季末") || text.contains("季度") -> 3
        else -> 13
    }
}

/** 取未来 N 天内即将到来的节点（按 whenText 粗匹配当月/下月，供"临近提醒"）。 */
fun upcomingNodes(nodes: List<AuthorityNode>, currentMonth: Int, limit: Int = 6): List<AuthorityNode> {
    val cur = nodes.filter { node ->
        val m = Regex("(\\d{1,2})月").find(node.whenText)?.groupValues?.get(1)?.toIntOrNull()
        m == currentMonth || m == currentMonth + 1 || node.whenText.contains("每月") || node.whenText.contains("每季")
    }
    return cur.take(limit)
}
