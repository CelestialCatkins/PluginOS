package com.pluginos.host.gateway

import android.content.Context
import com.pluginos.shared.capability.Capability
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** 用户授权记录：插件 × 能力，可随时吊销（《开发者文档》§4.3 第 4 步）。 */
class GrantStore(context: Context) {

    private val file = File(context.filesDir, "gateway/grants.json").apply { parentFile?.mkdirs() }
    private val lock = Any()
    private val grants: MutableMap<String, MutableSet<String>> = mutableMapOf()

    init {
        if (file.exists()) {
            runCatching {
                val o = JSONObject(file.readText())
                o.keys().forEach { id ->
                    val arr = o.getJSONArray(id)
                    grants[id] = (0 until arr.length()).map { arr.getString(it) }.toMutableSet()
                }
            }
        }
    }

    fun isGranted(pluginId: String, cap: Capability): Boolean = synchronized(lock) {
        grants[pluginId]?.contains(cap.id) == true
    }

    fun grant(pluginId: String, cap: Capability) = synchronized(lock) {
        grants.getOrPut(pluginId) { mutableSetOf() }.add(cap.id)
        persist()
    }

    fun deny(pluginId: String, cap: Capability) = synchronized(lock) {
        grants[pluginId]?.remove(cap.id)
        persist()
    }

    fun grantedOf(pluginId: String): Set<String> = synchronized(lock) {
        grants[pluginId]?.toSet() ?: emptySet()
    }

    fun revokeAll(pluginId: String) = synchronized(lock) {
        grants.remove(pluginId)
        persist()
    }

    private fun persist() {
        val o = JSONObject()
        grants.forEach { (id, set) -> o.put(id, JSONArray(set.toList())) }
        file.writeText(o.toString())
    }
}
