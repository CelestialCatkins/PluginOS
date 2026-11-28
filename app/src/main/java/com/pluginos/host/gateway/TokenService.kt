package com.pluginos.host.gateway

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.security.SecureRandom

/**
 * token 签发 / 吊销 / 校验（《开发者文档》§4.2）。
 * 持久化到 filesDir/gateway/tokens.json，宿主重启后吊销状态不丢失。
 */
class TokenService(context: Context) {

    private val file = File(context.filesDir, "gateway/tokens.json").apply { parentFile?.mkdirs() }
    private val lock = Any()
    private val random = SecureRandom()

    // pluginId -> TokenRecord
    private val tokens: MutableMap<String, TokenRecord> = mutableMapOf()

    data class TokenRecord(val token: String, val revoked: Boolean = false, val revokeReason: String? = null)

    init {
        if (file.exists()) {
            runCatching {
                val o = JSONObject(file.readText())
                o.keys().forEach { id ->
                    val r = o.getJSONObject(id)
                    tokens[id] = TokenRecord(
                        token = r.getString("token"),
                        revoked = r.optBoolean("revoked", false),
                        revokeReason = r.optString("revokeReason").ifEmpty { null }
                    )
                }
            }
        }
    }

    /** 插件加载并通过哈希签名校验后签发。重复签发会替换旧 token。 */
    fun issue(pluginId: String): String = synchronized(lock) {
        val bytes = ByteArray(24).also(random::nextBytes)
        val token = bytes.joinToString("") { "%02x".format(it) }
        tokens[pluginId] = TokenRecord(token)
        persist()
        token
    }

    fun revoke(pluginId: String, reason: String) = synchronized(lock) {
        tokens[pluginId]?.let {
            tokens[pluginId] = it.copy(revoked = true, revokeReason = reason)
            persist()
        }
    }

    fun isValid(pluginId: String, token: String): Boolean = synchronized(lock) {
        val r = tokens[pluginId] ?: return false
        !r.revoked && token.isNotEmpty() && r.token == token
    }

    fun isRevoked(pluginId: String): Boolean = synchronized(lock) { tokens[pluginId]?.revoked == true }

    fun revokeReason(pluginId: String): String? = synchronized(lock) { tokens[pluginId]?.revokeReason }

    fun current(pluginId: String): String? = synchronized(lock) {
        tokens[pluginId]?.takeIf { !it.revoked }?.token
    }

    fun remove(pluginId: String) = synchronized(lock) {
        tokens.remove(pluginId)
        persist()
    }

    private fun persist() {
        val o = JSONObject()
        tokens.forEach { (id, r) ->
            o.put(id, JSONObject().apply {
                put("token", r.token)
                put("revoked", r.revoked)
                put("revokeReason", r.revokeReason ?: "")
            })
        }
        file.writeText(o.toString())
    }
}
