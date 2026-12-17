package com.workbuddy.ashare.monitor.data.repository

import com.workbuddy.ashare.monitor.core.model.MarketSnapshot
import com.workbuddy.ashare.monitor.core.network.SseApi
import com.workbuddy.ashare.monitor.core.storage.AppPrefs
import com.workbuddy.ashare.monitor.core.util.mapConcurrent

/** 指数清单（上交所行情云一手）。 */
val INDEX_CODES = listOf(
    "000001" to "上证指数", "000300" to "沪深300", "000905" to "中证500",
    "000852" to "中证1000", "000016" to "上证50", "000688" to "科创50"
)

/** 行情仓库：一手抓取 + 本地快照持久化。 */
class MarketRepository(private val prefs: AppPrefs) {
    suspend fun refreshIndices(): Result<MarketSnapshot> = runCatching {
        val all = INDEX_CODES.mapConcurrent { (code, _) -> SseApi.snapshot(code) }
        val results = all.mapNotNull { it }
        if (results.isEmpty()) throw IllegalStateException("交易所行情接口暂不可用")
        val missing = INDEX_CODES.size - results.size
        val snapshot = MarketSnapshot(
            asOf = com.workbuddy.ashare.monitor.core.util.Format.nowStamp(),
            indices = results.map { com.workbuddy.ashare.monitor.core.model.IndexQuote(it.name, it.value, it.change, it.timestamp) },
            source = "上交所行情云 · 交易所原始行情",
            expectedCount = INDEX_CODES.size,
            missingCount = missing
        )
        prefs.put(AppPrefs.KEY_SNAPSHOT, snapshot)
        snapshot
    }

    fun loadSnapshot(): MarketSnapshot? = prefs.getObj<MarketSnapshot>(AppPrefs.KEY_SNAPSHOT)
}
