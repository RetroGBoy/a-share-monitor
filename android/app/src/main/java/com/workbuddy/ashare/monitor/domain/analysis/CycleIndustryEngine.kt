package com.workbuddy.ashare.monitor.domain.analysis

import com.workbuddy.ashare.monitor.core.model.StrategyIndicators

/**
 * 周期 × 产业板块 × 核心标的 + 量能/资金结构 的结构化推理引擎（纯逻辑，无 Android 依赖）。
 *
 * 立场声明（沿用一手源原则）：
 *  - 「周期—产业板块—核心标的」是静态规则样本，不是实时行业分类或荐股；标的均为 A 股真实代码，
 *    仅作「处于关键核心位置 / 核心利润池」的结构化示例，需以交易所披露与最新财报核查后使用。
 *  - 「资金流向」交易所并不提供逐笔实时资金流，故此处输出的是**可核查的观察框架 + 由量价推断的方向**，
 *    不编造实时北向/主力净流入数字；每一项都标注去哪里核查一手数据。
 *  - 方向一律用条件句，避免对未核实信息下定论。
 */

/** 周期—产业板块关联。cycleType: 信用周期 / 经济周期 / 康波周期。 */
data class CycleBoard(
    val cycleType: String,
    val phase: String,
    val sector: String,
    val logic: String,
    val verify: String
)

/** 处于关键核心位置 / 核心利润池的股票标的（静态样本，非推荐）。 */
data class CoreStock(
    val code: String,
    val name: String,
    val chain: String,
    val position: String,   // 关键核心位置 / 核心利润池 / 卡脖子 / 资源占位
    val logic: String,
    val verify: String
)

/** 量能比（成交量 vs 波动）分析结果。 */
data class VolumeVolatility(
    val vvRatio: Double,      // 量能比 = 量比 / 波动倍数
    val label: String,
    val state: String,
    val note: String,
    val strategy: String
)

/** 单一资金来源观察项（框架，非实时数字）。 */
data class FundSource(
    val name: String,
    val side: String,         // 增量 / 缩量 / 双向
    val trace: String,        // 来龙去脉
    val verify: String        // 一手核查渠道
)

/** 量能与资金结构总分析。 */
data class VolumeFundAnalysis(
    val volume: VolumeVolatility,
    val sources: List<FundSource>,
    val increment: String,    // 增量/缩量结论（条件句）
    val basis: String
)

/** 内置周期—产业板块样本库。 */
val CYCLE_BOARDS: List<CycleBoard> = listOf(
    // ===== 信用周期 =====
    CycleBoard("信用周期", "社融扩张", "券商 / 成长", "社融增速回升→信用宽松→利率敏感的成长与券商估值受益", "央行社融/M2月报、10年国债收益率"),
    CycleBoard("信用周期", "社融扩张", "工业母机 / 资本品", "企业融资成本下降→制造业资本开支回升→设备类订单改善", "企业中长期贷款、制造业PMI"),
    CycleBoard("信用周期", "M1-M2剪刀差走阔", "有色 / 化工 / 机械", "企业活期增多→经济活跃度上行→顺周期与价值股受益", "M1/M2同比、PPI"),
    CycleBoard("信用周期", "信用收缩", "高股息 / 现金流稳健", "信用收紧→估值承压→低估值高股息与稳定现金流防御", "社融存量增速、信用债利差"),
    // ===== 经济周期 =====
    CycleBoard("经济周期", "基钦·被动去库→主动补库", "上游资源 / 中游制造", "需求边际改善→补库启动→上游资源与中游制造弹性最大", "工业企业库存同比、营收增速"),
    CycleBoard("经济周期", "朱格拉·设备投资上行", "工业母机 / 自动化 / 电力设备", "设备更新与资本开支回升→资本品订单确定性受益", "设备工器具投资增速、机床产量"),
    CycleBoard("经济周期", "库兹涅茨·地产建筑", "建材 / 家居 / 工程机械", "建筑与地产链景气→地产后周期与工程机械需求联动", "地产销售面积、新开工、建材价格"),
    CycleBoard("经济周期", "康波·技术革命", "AI / 半导体 / 新能源", "主导技术群扩散→算力与能源基础设施先行受益", "产业资本开支、渗透率曲线"),
    // ===== 康波周期 =====
    CycleBoard("康波周期", "第五波→第六波技术革命", "AI算力 / 光模块", "信息技术长波向 AI 迁移→算力带宽瓶颈→高速光模块量价齐升", "海外云厂capex、800G/1.6T出货"),
    CycleBoard("康波周期", "第五波→第六波技术革命", "半导体设备 / 先进封装", "国产替代 + 先进制程→设备材料与HBM封装卡位核心环节", "晶圆厂capex、国产化率、HBM良率"),
    CycleBoard("康波周期", "新能源技术群扩散", "动力电池 / 储能 / 光伏新技术", "能源转型长波→电池与新技术环节核心利润池，防产能过剩", "装机量、渗透率、毛利率")
)

/**
 * 内置核心标的样本库（A 股真实代码；静态示例，非实时推荐，需核查最新披露）。
 * position 标注其处于产业链的关键核心位置 / 核心利润池，logic 为结构化归因，非确定性结论。
 */
val CORE_STOCKS: List<CoreStock> = listOf(
    CoreStock("600519", "贵州茅台", "消费", "核心利润池", "高端白酒定价权与高毛利，消费核心资产", "最新财报毛利率/预收款、批价"),
    CoreStock("300750", "宁德时代", "新能源车", "核心利润池", "动力电池规模与技术壁垒，产业链议价权强", "装机量、毛利率、产能利用率"),
    CoreStock("002594", "比亚迪", "新能源车", "核心利润池", "整车+电池垂直一体化，规模与成本优势", "月度销量、单车盈利、电池外供"),
    CoreStock("688981", "中芯国际", "半导体", "关键核心位置", "大陆晶圆代工龙头，先进制程国产化核心", "产能利用率、资本开支、制程进展"),
    CoreStock("002371", "北方华创", "半导体", "卡脖子", "半导体设备平台型龙头，刻蚀/薄膜国产替代核心", "订单、出货、国产化率"),
    CoreStock("300308", "中际旭创", "AI算力", "核心利润池", "高速光模块全球份额领先，AI带宽核心受益", "800G/1.6T出货、海外capex"),
    CoreStock("601899", "紫金矿业", "资源品", "资源占位", "铜金资源储量与成本曲线左侧，定价弹性", "金属价格、产量、库存周期"),
    CoreStock("600900", "长江电力", "公用事业", "核心利润池", "水电现金流稳定、分红确定，防御核心资产", "来水量、发电量、分红率"),
    CoreStock("300124", "汇川技术", "智能制造", "关键核心位置", "工控与电驱平台型龙头，设备更新受益", "工控订单、新能源电驱装机"),
    CoreStock("688012", "中微公司", "半导体", "卡脖子", "刻蚀设备国产替代核心，先进制程受益", "订单、验证进度、国产化率")
)

/** 按周期类型筛选产业板块。传 "全部" 返回所有。 */
fun boardsByCycle(cycleType: String): List<CycleBoard> =
    if (cycleType == "全部") CYCLE_BOARDS else CYCLE_BOARDS.filter { it.cycleType == cycleType }

/** 周期类型清单（用于筛选 chips）。 */
fun cycleTypeNames(): List<String> = listOf("全部", "信用周期", "经济周期", "康波周期")

/** 核心标的位置标签清单。 */
fun corePositionNames(): List<String> = listOf("全部", "核心利润池", "关键核心位置", "卡脖子", "资源占位")

/** 按产业链/位置筛选核心标的（keyword 匹配 chain/name/logic）。 */
fun screenCoreStocks(position: String = "全部", keyword: String = ""): List<CoreStock> {
    val k = keyword.trim().lowercase()
    return CORE_STOCKS.filter { s ->
        val posOk = position == "全部" || s.position == position
        val kwOk = k.isEmpty() || (s.chain + s.name + s.code + s.logic).lowercase().contains(k)
        posOk && kwOk
    }
}

/**
 * 量能比分析：把「成交量放大倍数」与「波动率」结合，判断量价配合的健康度。
 * 基准波动 2.0%（ATR 经验阈值）；vvRatio = 量比 / (atrPct / 2.0)。
 */
fun analyzeVolumeVolatility(volRatio: Double, atrPct: Double): VolumeVolatility {
    val volMul = (atrPct / 2.0).coerceAtLeast(0.3)
    val vv = volRatio / volMul
    val vvR = round2(vv)
    val state: String; val label: String; val note: String; val strategy: String
    when {
        vv >= 1.5 && volRatio >= 1.2 -> {
            label = "量增价稳·健康"; state = "放量而波动可控"
            note = "量比${volR(volRatio)}、波动${atrPct}%：增量资金承接良好，趋势相对健康（若价稳）"
            strategy = "可顺势持有，回踩不破均线再加；若放量滞涨则警惕派发"
        }
        vv >= 1.5 && volRatio < 1.2 -> {
            label = "缩量低波·蓄势"; state = "波动收敛、量能温和"
            note = "波动${atrPct}%低于基准而量比${volR(volRatio)}：多空分歧小，常为变盘前夜"
            strategy = "等待放量选择方向，不提前重仓；突破放量再跟随"
        }
        vv < 0.8 && volRatio >= 1.2 -> {
            label = "放量剧震·分歧"; state = "量能放大伴随高波动"
            note = "量比${volR(volRatio)}但波动${atrPct}%偏高：分歧加大，可能是高位派发或恐慌抛售"
            strategy = "降低仓位、避免追涨杀跌；等波动回落再看方向"
        }
        else -> {
            label = "量波均衡·常态"; state = "量能与波动大体匹配"
            note = "量比${volR(volRatio)}、波动${atrPct}%：无明显异动，按趋势与位置信号操作"
            strategy = "维持既定仓位，关注量能是否持续放大形成方向"
        }
    }
    return VolumeVolatility(vvR, label, state, note, strategy)
}

/** 资金来源观察框架（非实时数字；每项明确来龙去脉与一手核查渠道）。 */
val FUND_SOURCES: List<FundSource> = listOf(
    FundSource("新发公募/ETF", "双向", "新基金发行与ETF申购带来增量；赎回则缩量。资金经基金建仓流入重仓板块", "基金公司公告、交易所ETF份额、基金季报"),
    FundSource("融资融券", "双向", "融资余额上升代表杠杆增量、偏好弹性方向；下降去杠杆缩量", "沪深交易所每日融资融券余额（一手）"),
    FundSource("北向/外资", "双向", "外资经陆股通配置大盘价值与核心资产；流出则压制白马（披露频率以监管最新规则为准）", "交易所陆股通披露、港交所数据"),
    FundSource("险资/社保/养老金", "增量", "长期资金偏好高股息与低估值蓝筹，配置型增量、换手低", "上市公司十大股东、保险资金运用披露"),
    FundSource("产业资本回购/增减持", "双向", "回购增持是产业端增量信号；大股东减持形成供给与情绪压力", "巨潮资讯法定披露公告（一手）"),
    FundSource("居民存款/开户", "双向", "开户与银证转账活跃度反映场外增量入场意愿，行情放大后加速", "交易所新增开户数据（披露口径）、券商数据")
)

/**
 * 量能与资金结构总分析：由实时量价（量比、涨跌、风格差）推断增量/缩量方向，
 * 再叠加资金来源观察框架。方向均为条件句，不编造实时资金流数字。
 */
fun analyzeVolumeFund(ind: StrategyIndicators): VolumeFundAnalysis {
    val volume = analyzeVolumeVolatility(ind.volRatio, ind.atrPct)
    val vv = volume.vvRatio
    val increment = when {
        ind.volRatio >= 1.3 && ind.r20 > 0 && vv >= 1.0 ->
            "若价稳量增（量比${volR(ind.volRatio)}、20日${pct(ind.r20)}）→ 偏增量资金入场，趋势健康度较高"
        ind.volRatio >= 1.3 && ind.r20 < 0 ->
            "若放量下跌（量比${volR(ind.volRatio)}、20日${pct(ind.r20)}）→ 偏抛压释放/资金流出，警惕继续缩量下探"
        ind.volRatio < 0.85 ->
            "若持续缩量（量比${volR(ind.volRatio)}）→ 增量不足、存量博弈，方向需等量能确认"
        else ->
            "量能温和（量比${volR(ind.volRatio)}）：增量与缩量均不明显，跟踪融资余额与ETF份额判断资金性质"
    }
    return VolumeFundAnalysis(
        volume = volume,
        sources = FUND_SOURCES,
        increment = increment,
        basis = "量价来自交易所一手日线；资金流为观察框架+条件推断，非实时资金流数字，需以标注渠道核查一手数据"
    )
}

private fun round2(v: Double): Double = Math.round(v * 100) / 100.0
private fun volR(v: Double): String = String.format(java.util.Locale.CHINA, "%.2f", v)
private fun pct(v: Double): String = String.format(java.util.Locale.CHINA, "%+.1f%%", v)
