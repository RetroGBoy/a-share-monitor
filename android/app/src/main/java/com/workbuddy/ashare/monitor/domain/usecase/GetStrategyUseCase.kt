package com.workbuddy.ashare.monitor.domain.usecase

import com.workbuddy.ashare.monitor.core.model.StrategyIndicators
import com.workbuddy.ashare.monitor.core.model.StrategyResult
import com.workbuddy.ashare.monitor.core.network.SseApi
import com.workbuddy.ashare.monitor.core.storage.AppPrefs
import com.workbuddy.ashare.monitor.core.util.Format
import com.workbuddy.ashare.monitor.core.util.mapConcurrent
import com.workbuddy.ashare.monitor.domain.indicator.Indicators
import com.workbuddy.ashare.monitor.domain.strategy.StrategyEngine

/**
 * 实时策略用例：从交易所一手日线抓取 → 计算指标 → 运行策略引擎 → 持久化。
 * 业务论断全部基于实时数据，不使用历史固定结论。
 */
class GetStrategyUseCase(private val prefs: AppPrefs) {
    suspend operator fun invoke(): Result<StrategyResult> = runCatching {
        val kline = SseApi.dayK("000001", -130, -1)
            ?: throw IllegalStateException("日线接口暂不可用")

        val styleCodes = listOf("000688", "000852", "000016", "000300")
        val styleMap = styleCodes.mapConcurrent { code -> code to SseApi.dayK(code, -25, -1) }.toMap()

        val ind: StrategyIndicators = Indicators.compute(kline)
            ?: throw IllegalStateException("日线数据不足（需≥61条）")
        val styled = ind.copy(
            style = Indicators.styleFrom(styleMap),
            asOf = "${Format.nowStamp()} 抓取 · 上交所一手",
            live = true
        )
        prefs.put(AppPrefs.KEY_STRATEGY, styled)
        StrategyEngine.evaluate(styled)
    }

    fun cached(): StrategyIndicators? = prefs.getObj<StrategyIndicators>(AppPrefs.KEY_STRATEGY)
}
