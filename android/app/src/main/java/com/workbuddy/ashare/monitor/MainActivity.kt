package com.workbuddy.ashare.monitor

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.workbuddy.ashare.monitor.core.designsystem.FinTheme
import com.workbuddy.ashare.monitor.di.ServiceLocator
import com.workbuddy.ashare.monitor.feature.shell.AppShell
import com.workbuddy.ashare.monitor.ota.OtaCheckWorker
import com.workbuddy.ashare.monitor.ota.OtaNotifier

/**
 * 原生入口：ComponentActivity + Compose，不再继承 Capacitor BridgeActivity。
 * 全应用为原生 UI，OTA/设备/网络能力由原生 OtaManager 提供。
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ServiceLocator.init(this)
        OtaNotifier.ensureChannel(this)
        // 推送级实时 OTA：启动长连接 + 定时兜底
        ServiceLocator.otaPushManager().start()
        OtaCheckWorker.schedule(this)
        requestNotificationPermissionIfNeeded()
        setContent { FinTheme { AppShell() } }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(
                    this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1001
                )
            }
        }
    }
}
