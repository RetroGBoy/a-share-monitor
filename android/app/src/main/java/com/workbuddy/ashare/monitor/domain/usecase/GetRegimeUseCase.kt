package com.workbuddy.ashare.monitor.domain.usecase

import com.workbuddy.ashare.monitor.core.data.StaticRepo
import com.workbuddy.ashare.monitor.core.data.intOf
import com.workbuddy.ashare.monitor.core.data.num
import com.workbuddy.ashare.monitor.core.data.str
import com.workbuddy.ashare.monitor.core.network.SseApi
import com.workbuddy.ashare.monitor.domain.analysis.CycleTailRegimeEngine
import com.workbuddy.ashare.monitor.domain.analysis.RegimeInput
import java.util.Calendar

/**
 * 周期尾数 × 规律综合用例：从真实数据组装 RegimeInput → 综合评分引擎 → 确定方向。
 * - 位置分位：上证指数近10年真实日线，月末收盘算滚动分位（周期尾数，7指数验证过的最强因子）。
 * - 当前月窗口：由月份映射到 13 个季节窗口（近似，取覆盖该月的窗口）。
 * - 节点/月度/相位：从 static_data.json 的真实回测结果读取。
 * 纯数据组装 + 引擎，网络失败时位置因子缺失（不臆断），其余因子仍可给出方向。
 */
class GetRegimeUseCase {

    suspend operator fun invoke(): Result<RegimeVerdictWithInput> = runCatching {
        val month = Calendar.getInstance().get(Calendar.MONTH) + 1
        val wid = windowForMonth(month)

        // 位置分位：拉上证近 2500 根日线（约10年），月末收盘滚动分位
        val posPct = runCatching {
            val kline = SseApi.dayK("000001", -2500, -1)
            if (kline == null) null else CycleTailRegimeEngine.percentileFromKline(kline, windowMonths = 120)
        }.getOrNull()

        // 节点策略：当前窗口的样本外胜率/p/等级
        val ns = StaticRepo.obj("nodeStrategies")
        val item = ns.getAsJsonArray("items")?.firstOrNull { el ->
            el.isJsonObject && el.asJsonObject.str("wid") == wid
        }?.asJsonObject
        val primary = item?.getAsJsonObject("primary")
        val nodeOutWin = primary?.num("outWin", Double.NaN)?.takeIf { !it.isNaN() }
        val nodeOutP = try { primary?.get("outP")?.asDouble } catch (_: Exception) { null }
        val nodeGrade = primary?.str("grade") ?: ""

        // 月度统计：36年当前月上涨概率
        val monthWinRate = StaticRepo.obj("backtest")
            .getAsJsonObject("monthStats")?.getAsJsonObject(month.toString())
            ?.num("wr", Double.NaN)?.takeIf { !it.isNaN() }

        // 周期相位：当前主导相位（基钦春/朱格拉夏/库兹涅茨冬/康波秋 → 取基钦为短周期主导）
        val phase = StaticRepo.arr("cycles").firstOrNull()?.asJsonObject?.str("pc")

        val input = RegimeInput(
            posPercentile = posPct,
            nodeOutWin = nodeOutWin,
            nodeOutP = nodeOutP,
            nodeGrade = nodeGrade,
            monthWinRate = monthWinRate,
            cyclePhase = phase ?: ""
        )
        RegimeVerdictWithInput(input, CycleTailRegimeEngine.evaluate(input), wid, month)
    }

    /** 月份→季节窗口近似映射（13窗口覆盖12月，2月有两个窗口取躁动主升 w5）。 */
    private fun windowForMonth(month: Int): String = when (month) {
        1 -> "w2"
        2 -> "w5"
        3 -> "w6"
        4 -> "w7"
        5 -> "w8"
        6 -> "w9"
        7 -> "w10"
        8 -> "w11"
        9 -> "w12"
        10 -> "w13"
        11 -> "w1"
        12 -> "w1"
        else -> "w1"
    }
}

data class RegimeVerdictWithInput(
    val input: RegimeInput,
    val verdict: com.workbuddy.ashare.monitor.domain.analysis.RegimeVerdict,
    val wid: String,
    val month: Int
)
