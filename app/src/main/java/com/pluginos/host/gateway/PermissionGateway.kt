package com.pluginos.host.gateway

import com.pluginos.shared.capability.Capability
import com.pluginos.shared.protocol.DenyReason
import com.pluginos.shared.protocol.Limits

/** 网关只读视图，由 PluginManager 实现，避免循环依赖。 */
interface PluginRegistryView {
    fun exists(pluginId: String): Boolean
    fun isEnabled(pluginId: String): Boolean
    fun declaredCapabilities(pluginId: String): Set<String>
}

/**
 * 权限网关（《开发者文档》§4）。
 * 鉴权顺序固定：
 * 1 插件存在且启用 → 2 token 有效未吊销 → 3 能力在 manifest 白名单
 * → 4 用户已授权 → 5 频率与 payload 不超限 → 6 放行。
 * 每次 STATE_SYNC 与每次能力调用都必须过网关；连续 3 次失败自动吊销 token。
 */
class PermissionGateway(
    private val tokens: TokenService,
    private val grants: GrantStore,
    private val audit: AuditLog,
    private val registry: PluginRegistryView,
    private val rateLimiter: RateLimiter = RateLimiter(),
    private val onAutoRevoke: (pluginId: String, reason: String) -> Unit
) {

    sealed class AuthResult {
        data object Granted : AuthResult()
        data class Denied(val reason: String) : AuthResult()
    }

    private val failCounts = mutableMapOf<String, Int>()
    private val lock = Any()

    /** STATE_SYNC 鉴权：不校验具体能力，但校验频率与包大小。 */
    fun checkStateSync(pluginId: String, token: String, mode: String, payloadBytes: Int): AuthResult {
        val base = checkBase(pluginId, token)
        if (base is AuthResult.Denied) return finish(pluginId, base)

        if (!rateLimiter.tryAcquire(pluginId)) {
            return finish(pluginId, AuthResult.Denied(DenyReason.RATE_LIMITED))
        }
        val cap = if (mode == "full") Limits.FULL_MAX_BYTES else Limits.DIFF_MAX_BYTES
        if (payloadBytes > cap) {
            return finish(pluginId, AuthResult.Denied(DenyReason.PAYLOAD_TOO_LARGE))
        }
        return finish(pluginId, AuthResult.Granted)
    }

    /** 能力调用鉴权：完整六步。 */
    fun checkCapability(pluginId: String, token: String, capabilityId: String): AuthResult {
        val base = checkBase(pluginId, token)
        if (base is AuthResult.Denied) return finish(pluginId, base)

        if (capabilityId !in registry.declaredCapabilities(pluginId)) {
            return finish(pluginId, AuthResult.Denied(DenyReason.CAPABILITY_DENIED))
        }
        val cap = Capability.fromId(capabilityId)
            ?: return finish(pluginId, AuthResult.Denied(DenyReason.CAPABILITY_DENIED))
        if (!grants.isGranted(pluginId, cap)) {
            return finish(pluginId, AuthResult.Denied(DenyReason.CAPABILITY_DENIED))
        }
        return finish(pluginId, AuthResult.Granted)
    }

    private fun checkBase(pluginId: String, token: String): AuthResult {
        if (!registry.exists(pluginId) || !registry.isEnabled(pluginId)) {
            return AuthResult.Denied(DenyReason.PLUGIN_DISABLED)
        }
        if (tokens.isRevoked(pluginId)) return AuthResult.Denied(DenyReason.PLUGIN_REVOKED)
        if (!tokens.isValid(pluginId, token)) return AuthResult.Denied(DenyReason.TOKEN_INVALID)
        return AuthResult.Granted
    }

    private fun finish(pluginId: String, result: AuthResult): AuthResult {
        if (result is AuthResult.Denied) {
            audit.record(pluginId, result.reason, "鉴权失败")
            val count = synchronized(lock) {
                val c = (failCounts[pluginId] ?: 0) + 1
                failCounts[pluginId] = c
                c
            }
            if (count >= Limits.AUTH_FAIL_THRESHOLD) {
                val reason = "连续 ${Limits.AUTH_FAIL_THRESHOLD} 次鉴权失败（最近原因：${result.reason}）"
                tokens.revoke(pluginId, reason)
                synchronized(lock) { failCounts.remove(pluginId) }
                onAutoRevoke(pluginId, reason)
            }
        } else {
            synchronized(lock) { failCounts.remove(pluginId) }
        }
        return result
    }

    fun resetFailures(pluginId: String) = synchronized(lock) { failCounts.remove(pluginId) }
}
