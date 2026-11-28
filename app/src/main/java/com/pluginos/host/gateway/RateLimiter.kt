package com.pluginos.host.gateway

import com.pluginos.shared.protocol.Limits

/** 滑动窗口限流：状态推送 20 次/秒/插件（《开发者文档》§3.6）。 */
class RateLimiter(private val maxPerSecond: Int = Limits.STATE_RATE_PER_SEC) {

    private val windows: MutableMap<String, ArrayDeque<Long>> = mutableMapOf()

    @Synchronized
    fun tryAcquire(pluginId: String, now: Long = System.currentTimeMillis()): Boolean {
        val q = windows.getOrPut(pluginId) { ArrayDeque() }
        while (q.isNotEmpty() && now - q.first() >= 1000L) q.removeFirst()
        if (q.size >= maxPerSecond) return false
        q.addLast(now)
        return true
    }

    @Synchronized
    fun reset(pluginId: String) {
        windows.remove(pluginId)
    }
}
