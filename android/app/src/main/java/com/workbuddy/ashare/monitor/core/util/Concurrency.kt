package com.workbuddy.ashare.monitor.core.util

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * 批量并发请求工具：N 个请求的总耗时从「串行 sum(t)」降为「并发 max(t)」。
 *
 * 返回顺序与输入顺序严格一致（async 保留 index），因此调用方无需关心完成先后。
 * 用于替换 4 处串行抓取点：指数快照、风格日线、持仓行情、资讯聚合。
 */
suspend fun <T, R> Iterable<T>.mapConcurrent(transform: suspend (T) -> R): List<R> =
    coroutineScope {
        map { item -> async { transform(item) } }.awaitAll()
    }
