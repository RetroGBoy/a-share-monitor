package com.workbuddy.ashare.monitor.domain.usecase

import com.workbuddy.ashare.monitor.core.model.Holding
import com.workbuddy.ashare.monitor.core.model.StrategyIndicators
import com.workbuddy.ashare.monitor.core.model.StrategyResult
import com.workbuddy.ashare.monitor.core.network.StockHistoryApi
import com.workbuddy.ashare.monitor.core.util.mapConcurrent
import com.workbuddy.ashare.monitor.domain.indicator.Indicators
import com.workbuddy.ashare.monitor.domain.strategy.PortfolioStrategyResult
import com.workbuddy.ashare.monitor.domain.strategy.StrategyEngine
import com.workbuddy.ashare.monitor.domain.strategy.aggregatePortfolioStrategies

/**
 * 持仓组合策略用例：
 * 1. 对每只持仓并发抓取真实个股日线（新浪，第三方真实行情，逐票标注来源）；
 * 2. 计算指标 → 运行五维策略引擎 → 得到每只个股策略结果；
 * 3. 聚合为组合级建议（木桶效应取最保守档），大盘状态为背景参考。
 *
 * 单只抓取失败的个股被跳过（诚实标注），不阻断整体组合评估。
 */
class GetPortfolioStrategyUseCase {
    suspend operator fun invoke(
        holdings: List<Holding>,
        market: StrategyResult
    ): Result<PortfolioStrategyResult> = runCatching {
        val perStock = holdings.mapConcurrent { h ->
            val kline = StockHistoryApi.dayK(h.code) ?: return@mapConcurrent null
            val ind: StrategyIndicators = Indicators.compute(kline) ?: return@mapConcurrent null
            val tagged = ind.copy(
                index = "${h.code}${if (h.name.isNotBlank()) " ${h.name}" else ""}",
                asOf = StockHistoryApi.SOURCE,
                live = true
            )
            h.code to StrategyEngine.evaluate(tagged)
        }.filterNotNull()
        // 按持仓顺序保留（mapConcurrent 保序，过滤后仍保序）
        aggregatePortfolioStrategies(perStock.map { it.second }, market)
    }
}
