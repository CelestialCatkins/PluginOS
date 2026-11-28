package com.pluginos.host.keepalive

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.pluginos.host.R

/**
 * 保活三件套之一：前台服务常驻通知（《开发者文档》§8，MVP 必须包含）。
 * 插件运行期间保持前台服务；START_STICKY 配合 JobScheduler 兜底恢复。
 */
class KeepAliveService : Service() {

    companion object {
        const val CHANNEL_KEEPALIVE = "pluginos.keepalive"
        const val CHANNEL_ALERTS = "pluginos.alerts"
        private const val NOTIFICATION_ID = 1001

        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context) {
            val intent = Intent(context, KeepAliveService::class.java)
            context.startForegroundService(intent)
        }

        fun ensureChannels(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_KEEPALIVE, "保活通知", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "表示宿主正在维持插件运行环境，不建议关闭"
                }
            )
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ALERTS, "插件提醒", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "插件通知与 token 吊销等安全提醒"
                }
            )
        }
    }

    private lateinit var renewer: WakeLockRenewer

    override fun onCreate() {
        super.onCreate()
        ensureChannels(this)
        renewer = WakeLockRenewer(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        isRunning = true
        renewer.renew()
        WatchdogJobService.schedule(this)
        return START_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        renewer.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun buildNotification(): Notification =
        NotificationCompat.Builder(this, CHANNEL_KEEPALIVE)
            .setSmallIcon(R.drawable.ic_logo)
            .setContentTitle(getString(R.string.keepalive_notification_title))
            .setContentText(getString(R.string.keepalive_notification_body))
            .setOngoing(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
}
