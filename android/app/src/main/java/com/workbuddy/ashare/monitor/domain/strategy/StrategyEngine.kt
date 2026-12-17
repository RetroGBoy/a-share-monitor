package com.workbuddy.ashare.monitor.domain.strategy

import com.workbuddy.ashare.monitor.core.model.*
import com.workbuddy.ashare.monitor.core.util.Format
import kotlin.math.abs

/**
 * 五维策略引擎（忠实移植 strategyEngine）：趋势/动量/量能/位置/波动打分 → 状态 → 仓位/手法/触发。
 */
object StrategyEngine {

    fun evaluate(ind: StrategyIndicators): StrategyResult {
        val sig = mutableListOf<StrategySignal>()
        fun add(k: String, name: String, value: String, dir: Int, note: String) =
            sig.add(StrategySignal(k, name, value, dir, note))

        // 趋势
        val tDir = when {
            ind.aboveMA20 && ind.aboveMA60 && ind.maBull -> 2
            ind.aboveMA20 && ind.aboveMA60 -> 1
            !ind.aboveMA20 && !ind.aboveMA60 && ind.maBear -> -2
            !ind.aboveMA20 && !ind.aboveMA60 -> -1
            else -> 0
        }
        val tNote = "价${Format.fixed(ind.price,2)} ${if(ind.aboveMA20)"上" else "下"}MA20(${ind.ma20})、" +
                "${if(ind.aboveMA60)"上" else "下"}MA60(${ind.ma60})，均线${if(ind.maBull)"多头" else if(ind.maBear)"空头" else "纠缠"}"
        add("trend", "趋势结构", when { tDir>1->"多头排列"; tDir>0->"偏多"; tDir<0->"偏空"; else->"中性" }, tDir, tNote)

        // 动量
        var mDir = 0
        if (ind.r20 > 5) mDir += 1 else if (ind.r20 < -5) mDir -= 1
        if (ind.r5 > 3) mDir += 1 else if (ind.r5 < -3) mDir -= 1
        mDir = maxOf(-2, minOf(2, mDir))
        add("mom", "动量强弱", "5日${Format.signed(ind.r5)}% / 20日${Format.signed(ind.r20)}%", mDir,
            "近5日${if(ind.r5>0)"涨" else "跌"}${abs(ind.r5)}%，近20日${if(ind.r20>0)"涨" else "跌"}${abs(ind.r20)}%")

        // 量能
        val vDir: Int; val vNote: String
        if (ind.volRatio >= 1.3 && ind.r20 > 0) { vDir = 1; vNote = "放量上攻（量比${ind.volRatio}）且中期上行，增量资金配合" }
        else if (ind.volRatio >= 1.3 && ind.r20 < 0) { vDir = -1; vNote = "放量下跌（量比${ind.volRatio}）且中期走弱，抛压释放" }
        else if (ind.volRatio < 0.85) { vDir = 0; vNote = "缩量（量比${ind.volRatio}），观望浓，方向待确认" }
        else { vDir = 0; vNote = "量能温和（量比${ind.volRatio}），无明显异动" }
        add("vol", "量能配合", "量比 ${ind.volRatio}", vDir, vNote)

        // 位置
        val pDir: Int; val pNote: String
        if (ind.pos60 >= 80) { pDir = -1; pNote = "处60日高位(${ind.pos60}%)，追高风险上升" }
        else if (ind.pos60 <= 20) { pDir = 1; pNote = "处60日低位(${ind.pos60}%)，左侧布局价值显现" }
        else { pDir = 0; pNote = "处60日中位(${ind.pos60}%)，上下空间均衡" }
        add("pos", "区间位置", "${ind.pos60}%", pDir, pNote)

        // 波动
        val wDir: Int; val wNote: String
        if (ind.atrPct > 2.5) { wDir = -1; wNote = "波动率高(ATR ${ind.atrPct}%)，需降仓防回撤" }
        else { wDir = 0; wNote = "波动率中等(ATR ${ind.atrPct}%)，风险可控" }
        add("vola", "波动风险", "ATR ${ind.atrPct}%", wDir, wNote)

        // 综合打分
        val score = tDir * 2 + mDir + vDir + pDir + wDir
        var stateKey: String; var state: String
        when {
            score >= 4 -> { stateKey = "attack"; state = "趋势进攻" }
            score >= 2 -> { stateKey = "lean"; state = "偏多蓄势" }
            score >= -1 -> { stateKey = "range"; state = "震荡整理" }
            score >= -3 -> { stateKey = "defend"; state = "防守观望" }
            else -> { stateKey = "avoid"; state = "避险为主" }
        }
        if (ind.pos60 >= 80 && ind.volRatio >= 1.3 && ind.r20 < 3 && score < 2) { stateKey = "defend"; state = "高位派发风险" }
        if (ind.pos60 <= 15 && ind.r20 < -8 && score < 0 && ind.volRatio < 1.0 && ind.atrPct < 2.5) { stateKey = "left"; state = "超跌左侧机会" }
        if (!ind.aboveMA20 && ind.volRatio >= 1.3 && ind.r20 < -5) { stateKey = "avoid"; state = "破位避险" }

        val pos = positionMap(stateKey)
        val sp = ind.style.spread; val g = ind.style.growth; val vv = ind.style.value
        val style: String; val styleNote: String
        if (sp > 3) { style = "成长 / 小盘占优"; styleNote = "成长近20日${Format.signed(g)}% 强于价值${Format.signed(vv)}%，资金偏好弹性方向" }
        else if (sp < -3) { style = "价值 / 大盘占优"; styleNote = "价值近20日${Format.signed(vv)}% 强于成长${Format.signed(g)}%，资金抱团防御" }
        else { style = "风格均衡"; styleNote = "成长${Format.signed(g)}% 与价值${Format.signed(vv)}% 差异不大，无明显风格偏向" }

        val triggers = listOf(
            "向上升级：放量(量比>1.3)站上MA60 ${ind.ma60}，趋势转强",
            "向下降级：跌破MA20 ${ind.ma20} 且量比>1.2，转防守",
            "风险加速：ATR升破2.5% 或 60日分位跌破20%",
            "风格切换：成长-价值差(${Format.signed(sp)}%)收窄至±3%内转均衡"
        )

        return StrategyResult(score, state, stateKey, pos, style, styleNote, sig, actionMap(stateKey), triggers, ind)
    }

    private fun positionMap(key: String) = when (key) {
        "attack" -> PositionAdvice("7–9成", "趋势与量能共振，可积极", "#F0453A")
        "lean" -> PositionAdvice("5–7成", "顺势为主，留有余地", "#F0453A")
        "range" -> PositionAdvice("3–5成", "区间操作，高抛低吸", "#F4B942")
        "defend" -> PositionAdvice("1–3成", "控制回撤，降低敞口", "#FF9A3C")
        "avoid" -> PositionAdvice("0–2成", "现金为王，等待右侧信号", "#1DB673")
        "left" -> PositionAdvice("0–2成观察", "历史回测该状态次日偏弱，仅极小仓试探或空仓等待，严格止损", "#4A90FF")
        else -> PositionAdvice("3–5成", "区间操作", "#F4B942")
    }

    private fun actionMap(key: String) = when (key) {
        "attack" -> listOf("沿5日/10日均线持股，趋势不破不轻易下车", "放量突破可加仓，优先领涨主线", "跌破MA20且放量则止盈一半")
        "lean" -> listOf("逢回调至MA20附近分批介入", "持股待涨，不追高", "跌破MA20减仓转防守")
        "range" -> listOf("区间上沿减、下沿加，不追涨杀跌", "控制单一方向暴露", "等待放量选择方向再跟随")
        "defend" -> listOf("降低仓位，保留现金", "反弹至均线压力位减仓", "等待站上MA20再谈加仓")
        "avoid" -> listOf("以观望和现金为主", "不接飞刀，不逆势抄底", "等待缩量企稳 + 放量阳线组合")
        "left" -> listOf("历史统计：超跌左侧次日胜率仅约44%、收益偏弱，列为实验性观望状态", "原则上空仓或极小仓试探，等待缩量止跌 + 放量阳线确认再介入", "破前低立即止损，绝不摊平补仓")
        else -> emptyList()
    }
}
