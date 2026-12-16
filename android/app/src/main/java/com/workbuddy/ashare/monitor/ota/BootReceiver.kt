package com.workbuddy.ashare.monitor.ota

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.workbuddy.ashare.monitor.di.ServiceLocator

/** 开机 / 应用升级后恢复推送与定时检查。 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                try {
                    ServiceLocator.init(ctx)
                    val prefs = ServiceLocator.prefs()
                    ServiceLocator.otaPushManager().start()
                    // 定时兜底对开机场景更稳妥；应用内启动时也会注册，这里 KEEP 不重复
                    OtaCheckWorker.schedule(ctx)
                } catch (_: Exception) {
                    // 开机早期 ServiceLocator 依赖未就绪时静默跳过，应用启动时会补齐
                }
            }
        }
    }
}
