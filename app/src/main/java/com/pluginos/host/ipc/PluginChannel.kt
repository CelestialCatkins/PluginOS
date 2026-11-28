package com.pluginos.host.ipc

import android.net.LocalSocket
import android.net.LocalSocketAddress
import com.pluginos.shared.protocol.DenyReason
import com.pluginos.shared.protocol.Envelope
import com.pluginos.shared.protocol.FrameCodec
import com.pluginos.shared.protocol.Limits
import com.pluginos.shared.protocol.MessageType
import com.pluginos.shared.protocol.NackReason
import org.json.JSONObject
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException

/**
 * 插件侧 UDS 通道（宿主内会话使用，WASM 宿主函数也经此通道，保证一切过网关）。
 * ACK 超时 500ms，最多重传 3 次；仍失败触发熔断回调（《开发者文档》§3.5-4）。
 */
class PluginChannel(
    private val pluginId: String,
    private var token: String,
    initialSeq: Long,
    private val onCircuitBreak: (reason: String) -> Unit
) {

    private var socket: LocalSocket? = null
    private var input: DataInputStream? = null
    private var output: DataOutputStream? = null
    private var nextSeq: Long = initialSeq + 1
    private var lastAcked: Long = initialSeq
    private val lock = Any()

    val currentSeq: Long get() = lastAcked

    fun connect() {
        val s = LocalSocket()
        s.connect(LocalSocketAddress(UdsServer.SOCKET_NAME, LocalSocketAddress.Namespace.ABSTRACT))
        s.soTimeout = Limits.ACK_TIMEOUT_MS.toInt()
        socket = s
        input = DataInputStream(s.inputStream.buffered())
        output = DataOutputStream(s.outputStream.buffered())
    }

    fun close() {
        runCatching { socket?.close() }
        socket = null; input = null; output = null
    }

    fun updateToken(newToken: String) = synchronized(lock) { token = newToken }

    /** 推送状态（diff / full）。失败重试后熔断。 */
    fun sendState(payload: JSONObject): Boolean = synchronized(lock) {
        var attempt = 0
        var seq = nextSeq
        while (attempt <= Limits.MAX_RETRY) {
            val env = Envelope.withPayload(MessageType.STATE_SYNC, pluginId, token, seq, payload)
            val response = try {
                request(env)
            } catch (e: IOException) {
                null // ACK 超时
            }
            when {
                response == null -> attempt++ // 超时重传
                response.type == MessageType.ACK && response.seq == seq -> {
                    lastAcked = seq
                    nextSeq = seq + 1
                    return true
                }
                response.type == MessageType.NACK -> {
                    when (response.reason) {
                        NackReason.SEQ_GAP -> {
                            // 序号错位：回到 lastAcked+1 重发
                            seq = lastAcked + 1
                            attempt++
                        }
                        NackReason.HASH_MISMATCH -> attempt++ // 重新计算哈希重发
                        else -> {
                            onCircuitBreak("状态包非法：${response.reason}")
                            return false
                        }
                    }
                }
                response.type == MessageType.AUTH_DENIED -> {
                    if (response.reason == DenyReason.RATE_LIMITED ||
                        response.reason == DenyReason.PAYLOAD_TOO_LARGE
                    ) {
                        // 限流/超限不重试，直接上报（插件必须批量合并）
                        onCircuitBreak("状态推送被拒绝：${response.reason}")
                        return false
                    }
                    onCircuitBreak("鉴权失败：${response.reason}")
                    return false
                }
                else -> attempt++
            }
        }
        onCircuitBreak("ACK 超时重传 ${Limits.MAX_RETRY} 次仍失败，状态同步已暂停")
        return false
    }

    /** 能力调用：同样必须携带 token 过网关。 */
    fun callCapability(capabilityId: String, args: JSONObject): JSONObject? = synchronized(lock) {
        val payload = JSONObject().apply {
            put("capability", capabilityId)
            put("args", args)
        }
        val env = Envelope.withPayload(MessageType.CAPABILITY_CALL, pluginId, token, 0L, payload)
        return try {
            val response = request(env)
            when (response.type) {
                MessageType.CAPABILITY_RESULT -> response.payload
                MessageType.AUTH_DENIED -> JSONObject().apply {
                    put("ok", false)
                    put("error", response.reason ?: "AUTH_DENIED")
                }
                else -> null
            }
        } catch (e: IOException) {
            null
        }
    }

    private fun request(env: Envelope): Envelope {
        val out = output ?: throw IOException("channel not connected")
        val input = input ?: throw IOException("channel not connected")
        FrameCodec.write(out, env)
        return FrameCodec.read(input)
    }
}
