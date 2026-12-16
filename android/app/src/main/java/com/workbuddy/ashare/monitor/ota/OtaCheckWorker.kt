package com.workbuddy.ashare.monitor.ota

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.workbuddy.ashare.monitor.di.ServiceLocator
import java.util.concurrent.TimeUnit

/**
 * 定时兜底检查：WebSocket 长连接可能被系统“打盹”机制或国产 ROM 杀掉，
 * 该 Worker 每 6 小时（WorkManager 最小周期 15 分钟）在联网且充电/空闲时拉一次清单，
 * 确保即使错过推送也能最终收到更新。
 */
class OtaCheckWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result {
        return try {
            val ota = ServiceLocator.otaManager()
            val info = kotlinx.coroutines.runBlocking { ota.checkUpdate() }.getOrNull()
            if (info?.hasApkUpdate == true) {
                val mf = info.manifest
                val version = mf["apkVersion"]?.toString() ?: ""
                val url = mf["apkUrl"]?.toString() ?: ""
                val md5 = mf["apkMd5"]?.toString() ?: ""
                if (url.isNotBlank()) {
                    val result = kotlinx.coroutines.runBlocking { ota.downloadApk(url, version, md5.ifBlank { null }) }
                    result.getOrNull()?.let { apk ->
                        OtaNotifier.show(
                            applicationContext, "发现新版本 $version",
                            "已下载完成，点击安装。", ota.installIntent(apk)
                        )
                    }
                }
            }
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val WORK_NAME = "ota_periodic_check"

        fun schedule(ctx: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<OtaCheckWorker>(6, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
                WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request
            )
        }
    }
}
