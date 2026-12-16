package com.workbuddy.ashare.monitor.domain.strategy

import com.workbuddy.ashare.monitor.core.model.AdaptProfile
import com.workbuddy.ashare.monitor.core.model.StrategyResult
import com.workbuddy.ashare.monitor.core.util.Format

/** 参与者画像：利益/优势/约束/行为/偏差/规则/仓位系数。 */
data class Participant(
    val name: String, val interest: String, val biases: List<String>,
    val rules: List<String>, val mult: Double
)

/** 适配输出。 */
data class AdaptResult(
    val participantName: String,
    val riskName: String,
    val styleName: String,
    val fitLabel: String,
    val position: String,
    val positionNum: Double,
    val ruleChecks: List<Pair<String, String>>,
    val biases: List<Triple<String, String, String>>,
    val actions: List<String>,
    val stateName: String
)

object Adapter {
    private val PARTICIPANTS = mapOf(
        "retail" to Participant("散户投资者", "资金增值、进出灵活、无业绩排名压力", listOf("损失厌恶","羊群效应","过度自信","处置效应"), listOf("t1","limit","hours","suit"), 0.9),
        "hotmoney" to Participant("短线游资", "高弹性短线收益、题材情绪溢价", listOf("羊群效应","过度自信","确认偏误"), listOf("t1","limit","hours"), 1.1),
        "fund" to Participant("公募基金", "相对收益、跑赢业绩比较基准、年终排名", listOf("羊群效应","锚定效应"), listOf("position","suit","hours","t1"), 1.0),
        "private" to Participant("私募基金", "绝对收益、控制回撤、净值曲线平滑", listOf("损失厌恶","处置效应"), listOf("position","margin","hours","t1"), 0.85),
        "industrial" to Participant("产业资本", "产业协同、低位增持、长期价值兑现", listOf("锚定效应","过度自信"), listOf("reduce","t1","limit"), 0.7),
        "foreign" to Participant("外资机构", "稳定回报、全球资产配置、人民币汇率收益", listOf("羊群效应","锚定效应"), listOf("suit","t1","hours"), 0.8),
        "insurance" to Participant("保险 / 社保", "长期稳健收益、负债端匹配、高股息", listOf("锚定效应","损失厌恶"), listOf("position","suit","t1"), 0.65)
    )
    private val RISK = mapOf(
        "conservative" to Pair("保守", 0.6),
        "moderate" to Pair("稳健", 0.9),
        "aggressive" to Pair("激进", 1.2)
    )
    // 手法对各状态的适配分：attack lean range defend avoid left
    private val STYLES = mapOf(
        "trend" to Triple("趋势跟随", listOf(3,3,1,0,0,0), "顺均线方向持股，趋势破坏即离场"),
        "swing" to Triple("波段操作", listOf(2,2,3,1,0,2), "区间高抛低吸，箱体上下沿加减仓"),
        "dip" to Triple("低吸布局", listOf(1,2,3,2,1,3), "回调到支撑分批买入，不追高"),
        "board" to Triple("打板追涨", listOf(3,2,1,0,0,0), "涨停板排队买入，博取连板溢价"),
        "dca" to Triple("定投摊薄", listOf(2,2,2,2,2,3), "固定周期定额投入，淡化择时"),
        "arbitrage" to Triple("套利 / 对冲", listOf(2,2,3,2,2,1), "跨期/跨品种/期现价差获利，市场中性")
    )
    private val STATE_ORDER = listOf("attack","lean","range","defend","avoid","left")
    private val FIT_LABEL = listOf("不适用","谨慎","中性","适配")
    private val RULES = mapOf(
        "t1" to Pair("T+1 交易制度", "当日买入次一交易日方可卖出，追高无法当日止损，须防隔夜跳空"),
        "limit" to Pair("涨跌停限制", "主板±10%，创业板/科创板±20%，北交所±30%，ST±5%"),
        "hours" to Pair("交易时段", "9:30–11:30、13:00–15:00，开盘与尾盘波动最剧烈"),
        "suit" to Pair("投资者适当性", "科创板/创业板需2年经验+资产门槛，无权限先用宽基ETF替代"),
        "position" to Pair("仓位与集中度纪律", "公募双十（单票≤10%），避免一只票拖垮整体净值"),
        "margin" to Pair("融资融券规则", "维持担保比例≥130%，杠杆放大回撤，弱势慎用"),
        "reduce" to Pair("减持与窗口期规定", "破发/破净/分红不达标不得减持，董监高窗口期禁买卖")
    )
    private val BIASES = mapOf(
        "损失厌恶" to Pair("亏损时拒绝止损，越跌越扛，最终深套", "预设止损位并机械执行，用仓位控制代替扛单"),
        "羊群效应" to Pair("追涨杀跌、扎堆抱团，高位接盘/低位割肉", "逆问逻辑还在吗，与大众一致时反而降低仓位"),
        "过度自信" to Pair("频繁交易、满仓单票、低估风险", "限定交易次数与单票上限，记录每笔决策理由复盘"),
        "处置效应" to Pair("过早卖出盈利股、死扛亏损股", "让利润奔跑、按计划止损，设定盈亏比≥2:1"),
        "锚定效应" to Pair("死盯成本价或历史高点，错失调仓时机", "只看当下数据与逻辑，忘掉买入价"),
        "确认偏误" to Pair("只看支持持仓的信息，忽视反向信号", "主动寻找反方观点，把触发条件当硬性纪律执行")
    )
    private val STATE_BIAS = mapOf(
        "attack" to listOf("过度自信","羊群效应"), "lean" to listOf("羊群效应","锚定效应"),
        "range" to listOf("锚定效应","处置效应"), "defend" to listOf("损失厌恶","处置效应"),
        "avoid" to listOf("损失厌恶","确认偏误"), "left" to listOf("确认偏误","损失厌恶")
    )

    fun adapt(state: StrategyResult, profile: AdaptProfile): AdaptResult {
        val p = PARTICIPANTS[profile.participant] ?: PARTICIPANTS["retail"]!!
        val (riskName, riskMult) = RISK[profile.risk] ?: RISK["moderate"]!!
        val (styleName, fits, styleDesc) = STYLES[profile.style] ?: STYLES["trend"]!!
        val idx = STATE_ORDER.indexOf(state.stateKey).coerceAtLeast(0)
        val fit = fits.getOrElse(idx) { 1 }
        val fitLabel = FIT_LABEL.getOrElse(fit) { "中性" }

        var pos = Format.midOf(state.pos.range) * riskMult * p.mult * (0.85 + fit * 0.05)
        if (fit <= 0) pos *= 0.5
        pos = pos.coerceIn(0.0, 10.0)
        val posText = if (pos < 1) "空仓 / 观察" else "${Format.fixed(pos, 1)} 成"

        val ruleKeys = (p.rules + profile.rules).toSet().toList()
        val ruleChecks = ruleKeys.mapNotNull { RULES[it]?.let { r -> r.first to r.second } }

        val biasKeys = (p.biases + (STATE_BIAS[state.stateKey] ?: emptyList())).distinct().take(4)
        val biases = biasKeys.mapNotNull { BIASES[it]?.let { b -> Triple(it, b.first, b.second) } }

        val actions = listOf(
            "市场状态「${state.state}」，${p.name}应以「${p.interest.split("、")[0]}」为首要目标",
            "手法「$styleName」当前$fitLabel：${if(fit>=3)"适合明确方向" else if(fit<=0)"当前高危，慎用" else "需控制节奏"}",
            styleDesc,
            "硬约束遵守：${ruleChecks.size} 项规则须逐条核对",
            "心理防线：${biases.firstOrNull()?.third ?: "保持纪律"}"
        )

        return AdaptResult(p.name, riskName, styleName, fitLabel, posText, pos,
            ruleChecks, biases, actions, state.state)
    }
}
