package com.pluginos.host.keepalive

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** 开机后恢复保活环境；插件状态由 HostCore 基于 lastSeq + 全量校验恢复。 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            KeepAliveService.ensureChannels(context)
            KeepAliveService.start(context)
        }
    }
}
