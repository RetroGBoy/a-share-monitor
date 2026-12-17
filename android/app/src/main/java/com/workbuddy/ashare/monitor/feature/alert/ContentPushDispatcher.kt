package com.workbuddy.ashare.monitor.feature.alert

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.workbuddy.ashare.monitor.MainActivity
import com.workbuddy.ashare.monitor.R
import com.workbuddy.ashare.monitor.core.model.FeedItem
import com.workbuddy.ashare.monitor.core.storage.AppPrefs
import com.workbuddy.ashare.monitor.domain.analysis.ImportanceLevel
import com.workbuddy.ashare.monitor.domain.analysis.PushDecision
import com.workbuddy.ashare.monitor.domain.analysis.PushPlanner

/**
 * 内容重要性分级推送（Android 通知层薄封装）。
 *
 * 纯决策在 PushPlanner/ImportanceEngine/ContrarianSignalEngine（可 JVM 单测）；
 * 本类只负责：读配置 → 调用编排 → 发系统通知 → 记录已推送去重。
 *
 * 推送纪律：仅 P0/P1；每次上限；去重；反常识文案带非确定性边界；关闭开关时不打扰。
 */
object ContentPushDispatcher {

    private const val CHANNEL_ID = "content_alert"
    private const val SUMMARY_CHANNEL = "content_alert_summary"

    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(NotificationChannel(
                    CHANNEL_ID, "重大内容提醒", NotificationManager.IMPORTANCE_HIGH
                ).apply { description = "持仓相关的重大风险与反常识信号推送" })
            }
            if (nm.getNotificationChannel(SUMMARY_CHANNEL) == null) {
                nm.createNotificationChannel(NotificationChannel(
                    SUMMARY_CHANNEL, "内容推送汇总", NotificationManager.IMPORTANCE_LOW
                ).apply { description = "每次刷新推送了几条内容" })
            }
        }
    }

    /**
     * 对本次抓取的资讯做分级推送。无返回值的副作用方法，供 ViewModel 在刷新成功后调用。
     * @return 本次实际推送条数（便于 UI/测试观察）
     */
    fun dispatch(
        ctx: Context,
        prefs: AppPrefs,
        items: List<FeedItem>
    ): Int {
        if (!prefs.contentPushEnabled() || items.isEmpty()) return 0
        ensureChannel(ctx)

        val decisions: List<PushDecision> = PushPlanner.plan(
            items = items,
            alreadyPushed = prefs.pushedKeys(),
            contrarianEnabled = prefs.contrarianEnabled(),
            maxPerRefresh = prefs.contentPushMax()
        )
        if (decisions.isEmpty()) return 0

        decisions.forEachIndexed { idx, d ->
            showNotification(ctx, d, idx)
        }
        // 用决策自带的 key 标记已推送，避免按标题反查原始条目（标题可能重复/被改写）
        prefs.markPushed(decisions.map { it.key }.toSet())
        return decisions.size
    }

    private fun showNotification(ctx: Context, d: PushDecision, idx: Int) {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        else PendingIntent.FLAG_UPDATE_CURRENT
        val pi = PendingIntent.getActivity(ctx, idx + 2000, Intent(ctx, MainActivity::class.java), flags)
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        val n = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_update)
            .setContentTitle("[${d.level.label}] ${d.title}".take(60))
            .setContentText(d.notificationText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(d.notificationText))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setPriority(if (d.level == ImportanceLevel.P0)
                NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .build()
        nm.notify(3000 + idx, n)
    }
}
