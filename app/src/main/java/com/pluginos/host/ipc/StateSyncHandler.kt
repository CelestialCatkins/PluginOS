package com.pluginos.host.ipc

import com.pluginos.host.capability.CapabilityExecutor
import com.pluginos.host.gateway.PermissionGateway
import com.pluginos.host.pluginmanager.PluginManager
import com.pluginos.host.renderer.UiStateStore
import com.pluginos.shared.protocol.Envelope
import com.pluginos.shared.protocol.Hashing
import com.pluginos.shared.protocol.MessageType
import com.pluginos.shared.protocol.NackReason
import org.json.JSONObject

/**
 * 状态同步处理（《开发者文档》§3.5 状态一致性规则）：
 * 每条 STATE_SYNC 都鉴权 → 哈希校验 → seq 单调校验 → payload 校验合并 → ACK。
 */
class StateSyncHandler(
    private val gateway: PermissionGateway,
    private val plugins: PluginManager,
    private val uiStore: UiStateStore,
    private val capabilities: CapabilityExecutor
) {

    fun onMessage(env: Envelope): Envelope = when (env.type) {
        MessageType.STATE_SYNC -> onStateSync(env)
        MessageType.CAPABILITY_CALL -> onCapabilityCall(env)
        else -> Envelope(
            type = MessageType.NACK, pluginId = env.pluginId, seq = env.seq,
            reason = NackReason.PAYLOAD_INVALID
        )
    }

    private fun onStateSync(env: Envelope): Envelope {
        val payload = env.payload
            ?: return nack(env, NackReason.PAYLOAD_INVALID)
        val mode = payload.optString("mode")
        if (mode != "diff" && mode != "full") return nack(env, NackReason.PAYLOAD_INVALID)

        // 1. 每次 STATE_SYNC 必须鉴权（含限流、包大小）
        val payloadBytes = Hashing.canonicalJson(payload).toByteArray(Charsets.UTF_8).size
        val auth = gateway.checkStateSync(env.pluginId, env.token, mode, payloadBytes)
        if (auth is PermissionGateway.AuthResult.Denied) {
            return Envelope(type = MessageType.AUTH_DENIED, pluginId = env.pluginId, seq = env.seq, reason = auth.reason)
        }

        // 2. payloadHash 校验
        if (env.payloadHash != Hashing.payloadHash(payload)) {
            return nack(env, NackReason.HASH_MISMATCH)
        }

        // 3. seq 单调递增：重复或乱序一律 NACK，插件重发正确序号
        val lastSeq = plugins.get(env.pluginId)?.lastSeq ?: 0L
        if (env.seq != lastSeq + 1) {
            return nack(env, NackReason.SEQ_GAP)
        }

        // 4. 校验并合并状态
        val ok = when (mode) {
            "diff" -> {
                val ops = payload.optJSONArray("ops")
                ops != null && ops.length() > 0 && uiStore.applyDiff(env.pluginId, ops)
            }
            else -> {
                val tree = payload.optJSONObject("tree")
                tree != null && uiStore.applyFull(env.pluginId, tree)
            }
        }
        if (!ok) {
            // 全量校验失败：NACK 后要求插件发送 mode=full 快照
            return nack(env, NackReason.PAYLOAD_INVALID)
        }

        plugins.updateLastSeq(env.pluginId, env.seq)
        return Envelope(type = MessageType.ACK, pluginId = env.pluginId, seq = env.seq)
    }

    private fun onCapabilityCall(env: Envelope): Envelope {
        val payload = env.payload ?: return nack(env, NackReason.PAYLOAD_INVALID)
        val capId = payload.optString("capability")
        val auth = gateway.checkCapability(env.pluginId, env.token, capId)
        if (auth is PermissionGateway.AuthResult.Denied) {
            return Envelope(type = MessageType.AUTH_DENIED, pluginId = env.pluginId, seq = env.seq, reason = auth.reason)
        }
        val result = capabilities.execute(env.pluginId, capId, payload.optJSONObject("args") ?: JSONObject())
        return Envelope.withPayload(
            type = MessageType.CAPABILITY_RESULT,
            pluginId = env.pluginId,
            token = "",
            seq = env.seq,
            payload = result
        )
    }

    private fun nack(env: Envelope, reason: String) =
        Envelope(type = MessageType.NACK, pluginId = env.pluginId, seq = env.seq, reason = reason)
}
