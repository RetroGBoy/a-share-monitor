package com.workbuddy.ashare.monitor.data.repository

import com.workbuddy.ashare.monitor.core.model.FeedItem
import com.workbuddy.ashare.monitor.core.network.DynamicFeedApi

/**
 * 动态资讯仓库：聚合实时新闻 + 巨潮一手公告，内存缓存最近一次结果。
 * 不持久化「结论」，只缓存原始条目；每次刷新都重新联网抓取，保持数据链路动态。
 */
class FeedRepository {
    @Volatile private var cached: List<FeedItem> = emptyList()
    @Volatile private var lastFetch: Long = 0L

    fun cached(): List<FeedItem> = cached
    fun lastFetchAt(): Long = lastFetch

    suspend fun refresh(): Result<List<FeedItem>> = runCatching {
        val list = DynamicFeedApi.fetchAll()
        if (list.isEmpty()) throw IllegalStateException("动态数据源暂不可用")
        cached = list
        lastFetch = System.currentTimeMillis()
        list
    }
}
