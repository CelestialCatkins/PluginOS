package com.pluginos.host.keepalive

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.PowerManager

/**
 * 保活三件套之二：WakeLock 定时续期（《开发者文档》§8-2）。
 * 按需短时持有（10 分钟超时自动释放），每 9 分钟续期一次，避免长期耗电。
 */
class WakeLockRenewer(context: Context) {

    companion object {
        private const val HOLD_MS = 10 * 60 * 1000L
        private const val RENEW_INTERVAL_MS = 9 * 60 * 1000L
    }

    private val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val wakeLock: PowerManager.WakeLock =
        pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PluginOS:keepalive")
    private val handler = Handler(Looper.getMainLooper())
    private var active = false

    private val renewTask = object : Runnable {
        override fun run() {
            if (!active) return
            acquireOnce()
            handler.postDelayed(this, RENEW_INTERVAL_MS)
        }
    }

    fun renew() {
        if (active) return
        active = true
        handler.post(renewTask)
    }

    private fun acquireOnce() {
        // 带超时的 acquire：即使续期链路断裂，系统也会在超时后自动释放
        wakeLock.acquire(HOLD_MS)
    }

    fun release() {
        active = false
        handler.removeCallbacks(renewTask)
        if (wakeLock.isHeld) runCatching { wakeLock.release() }
    }
}
