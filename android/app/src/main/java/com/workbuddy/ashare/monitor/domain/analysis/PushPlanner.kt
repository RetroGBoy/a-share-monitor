package com.workbuddy.ashare.monitor.domain.analysis

import com.workbuddy.ashare.monitor.core.model.FeedItem

/**
 * 内容推送编排器（纯逻辑，无 Android 依赖）。
 *
 * 职责：把一批资讯按重要性分级 → 仅保留 P0/P1 → 去重 → 按重要性降序 → 上限截断 →
 * 若启用反常识则对每条计算反转信号并改写通知文案（附理论边界）。
 *
 * 推送纪律：
 *  - 只有 P0/P1 打断用户；P2/P3 仅进 App 内看板，不推送。
 *  - 同一条（标题+来源+分类）只推一次，去重。
 *  - 每次刷新最多 maxPerRefresh 条，防打扰。
 *  - 反常识信号文案必须带"非确定性/概率/参考"边界，绝不承诺确定性。
 */

data class PushDecision(
    val key: String,                 // 去重键（可直接交给持久化层标记已推送）
    val title: String,
    val level: ImportanceLevel,
    val importance: ImportanceVerdict,
    val notificationText: String,
    val contrarian: ContrarianVerdict?
)

object PushPlanner {

    /** 稳定去重键：标题+来源+分类。 */
    fun keyOf(item: FeedItem): String = "${item.title}|${item.source}|${item.category}"

    /**
     * 规划本次要推送的内容。
     * @param items 本次抓到的资讯
     * @param alreadyPushed 历史上已推送过的 key 集合
     * @param contrarianEnabled 是否启用反常识信号改写
     * @param maxPerRefresh 每次刷新最多推送条数
     */
    fun plan(
        items: List<FeedItem>,
        alreadyPushed: Set<String>,
        contrarianEnabled: Boolean,
        maxPerRefresh: Int
    ): List<PushDecision> {
        val graded = items.map { it to ImportanceEngine.grade(it) }
            .filter { (_, imp) -> imp.level == ImportanceLevel.P0 || imp.level == ImportanceLevel.P1 }
            .filter { (item, _) -> keyOf(item) !in alreadyPushed }
            .sortedByDescending { (_, imp) -> imp.score }

        return graded.take(maxPerRefresh.coerceAtLeast(0)).map { (item, imp) ->
            val contrarian = if (contrarianEnabled) inferContrarian(item) else null
            val text = buildNotificationText(item, imp, contrarian)
            PushDecision(keyOf(item), item.title, imp.level, imp, text, contrarian)
        }
    }

    /** 从文本与信源推断反常识信号所需的三个结构标志，再交给引擎判定。 */
    private fun inferContrarian(item: FeedItem): ContrarianVerdict? {
        val decision = runCatching { decideText(item.title, item.source, item.category) }.getOrNull()
            ?: return null
        val text = "${item.title} ${item.category}"
        val priorRumored = listOf("此前", "已普遍预计", "已充分预计", "市场普遍", "多次炒作", "早有传闻", "反复炒作")
            .any { text.contains(it) }
        val officialDisclosure = item.source.contains("巨潮") || item.source.contains("法定披露") ||
            item.source.contains("交易所") || item.source.contains("央行") || item.source.contains("官网") ||
            item.source.contains("证监会") || item.source.contains("监管")
        val volumeSpike = listOf("涨停", "连板", "天量", "放量", "爆炒", "巨量", "热搜")
            .any { text.contains(it) }
        return ContrarianSignalEngine.evaluate(item, decision, priorRumored, officialDisclosure, volumeSpike)
    }

    /** 通知文案：反常识信号触发时用其操作倾向 + 理论边界，否则用重要性摘要。 */
    private fun buildNotificationText(
        item: FeedItem,
        imp: ImportanceVerdict,
        contrarian: ContrarianVerdict?
    ): String {
        val base = imp.summary
        if (contrarian == null || !contrarian.triggered) return base
        val signal = when (contrarian.type) {
            ContrarianType.利好兑现风险 -> "【反常识·${contrarian.type.label}】"
            ContrarianType.利空出尽机会 -> "【反常识·${contrarian.type.label}】"
            ContrarianType.无 -> return base
        }
        return "$signal ${contrarian.impliedDirection}\n依据：${contrarian.theoryBasis}\n边界：${contrarian.caveat}"
    }
}

/** 给 ContrarianType 一个展示名，避免改动引擎数据类。 */
val ContrarianType.label: String
    get() = when (this) {
        ContrarianType.利好兑现风险 -> "利好兑现风险"
        ContrarianType.利空出尽机会 -> "利空出尽机会"
        ContrarianType.无 -> "无"
    }
