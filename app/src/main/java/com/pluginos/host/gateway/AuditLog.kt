package com.pluginos.host.gateway

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** 鉴权失败记录，权限中心按时间倒序展示（《界面设计》§4.4-4）。 */
class AuditLog(private val capacity: Int = 200) {

    data class Entry(
        val time: Long,
        val pluginId: String,
        val reason: String,
        val detail: String
    )

    private val _entries = MutableStateFlow<List<Entry>>(emptyList())
    val entries: StateFlow<List<Entry>> = _entries

    fun record(pluginId: String, reason: String, detail: String) {
        _entries.update { list ->
            (listOf(Entry(System.currentTimeMillis(), pluginId, reason, detail)) + list).take(capacity)
        }
    }

    fun of(pluginId: String): List<Entry> = _entries.value.filter { it.pluginId == pluginId }
}
