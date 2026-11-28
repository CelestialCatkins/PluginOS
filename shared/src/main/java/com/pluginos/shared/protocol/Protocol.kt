package com.pluginos.shared.protocol

import org.json.JSONArray
import org.json.JSONObject
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.security.MessageDigest

/**
 * IPC 协议常量与消息结构。
 * 对应《开发者文档》§3：UDS + JSON + 4 字节大端长度前缀。
 */
object MessageType {
    const val STATE_SYNC = "STATE_SYNC"
    const val ACK = "ACK"
    const val NACK = "NACK"
    const val AUTH_DENIED = "AUTH_DENIED"
    const val AUTH_GRANTED = "AUTH_GRANTED"
    const val PLUGIN_EVENT = "PLUGIN_EVENT"

    // MVP 扩展：能力调用与全量重同步请求（复用同一信封）
    const val CAPABILITY_CALL = "CAPABILITY_CALL"
    const val CAPABILITY_RESULT = "CAPABILITY_RESULT"
    const val RESYNC_REQUEST = "RESYNC_REQUEST"
}

object NackReason {
    const val SEQ_GAP = "SEQ_GAP"
    const val HASH_MISMATCH = "HASH_MISMATCH"
    const val PAYLOAD_INVALID = "PAYLOAD_INVALID"
}

object DenyReason {
    const val TOKEN_INVALID = "TOKEN_INVALID"
    const val CAPABILITY_DENIED = "CAPABILITY_DENIED"
    const val PLUGIN_REVOKED = "PLUGIN_REVOKED"
    const val PLUGIN_DISABLED = "PLUGIN_DISABLED"
    const val RATE_LIMITED = "RATE_LIMITED"
    const val PAYLOAD_TOO_LARGE = "PAYLOAD_TOO_LARGE"
}

/** §3.6 限流与包大小 + §5.2 沙箱约束，全部集中在此，禁止散落魔法值。 */
object Limits {
    const val PROTOCOL_VERSION = 1
    const val STATE_RATE_PER_SEC = 20
    const val DIFF_MAX_BYTES = 32 * 1024
    const val FULL_MAX_BYTES = 256 * 1024
    const val EXEC_TIMEOUT_MS = 200L
    const val MEMORY_MAX_BYTES = 64L * 1024 * 1024
    const val ACK_TIMEOUT_MS = 500L
    const val MAX_RETRY = 3
    const val AUTH_FAIL_THRESHOLD = 3
    const val FRAME_MAX_BYTES = 512 * 1024
    const val HOST_VERSION = "1.0.0"
}

/** 消息信封，字段与文档 §3.1 一致。 */
data class Envelope(
    val type: String,
    val pluginId: String,
    val token: String = "",
    val seq: Long = 0L,
    val timestamp: Long = System.currentTimeMillis(),
    val payloadHash: String = "",
    val reason: String? = null,
    val payload: JSONObject? = null,
    val version: Int = Limits.PROTOCOL_VERSION
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("version", version)
        put("type", type)
        put("pluginId", pluginId)
        put("token", token)
        put("seq", seq)
        put("timestamp", timestamp)
        put("payloadHash", payloadHash)
        if (reason != null) put("reason", reason)
        put("payload", payload ?: JSONObject())
    }

    companion object {
        fun fromJson(o: JSONObject): Envelope = Envelope(
            version = o.optInt("version", Limits.PROTOCOL_VERSION),
            type = o.optString("type"),
            pluginId = o.optString("pluginId"),
            token = o.optString("token"),
            seq = o.optLong("seq", 0L),
            timestamp = o.optLong("timestamp", 0L),
            payloadHash = o.optString("payloadHash"),
            reason = if (o.has("reason")) o.optString("reason") else null,
            payload = o.optJSONObject("payload")
        )

        /** 构造携带 payloadHash 的状态/能力消息。 */
        fun withPayload(type: String, pluginId: String, token: String, seq: Long, payload: JSONObject): Envelope =
            Envelope(
                type = type, pluginId = pluginId, token = token, seq = seq,
                payloadHash = Hashing.payloadHash(payload), payload = payload
            )
    }
}

object Hashing {
    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    /**
     * 规范化 JSON（键按字典序递归排序），保证收发双方对同一 payload
     * 计算出一致的 sha256，不受 JSONObject 键序影响。
     */
    fun canonicalJson(value: Any?): String = when (value) {
        null, JSONObject.NULL -> "null"
        is JSONObject -> {
            val keys = value.keys().asSequence().toList().sorted()
            keys.joinToString(",", "{", "}") { k ->
                JSONObject.quote(k) + ":" + canonicalJson(value.get(k))
            }
        }
        is JSONArray -> (0 until value.length()).joinToString(",", "[", "]") { i ->
            canonicalJson(value.get(i))
        }
        is String -> JSONObject.quote(value)
        is Boolean, is Int, is Long, is Double, is Float -> value.toString()
        else -> JSONObject.quote(value.toString())
    }

    fun payloadHash(payload: JSONObject?): String =
        sha256Hex(canonicalJson(payload ?: JSONObject()).toByteArray(Charsets.UTF_8))
}

/** 4 字节大端长度前缀 + UTF-8 JSON 帧。 */
object FrameCodec {
    fun write(out: DataOutputStream, env: Envelope) {
        val bytes = env.toJson().toString().toByteArray(Charsets.UTF_8)
        if (bytes.size > Limits.FRAME_MAX_BYTES) throw IOException("frame too large: ${bytes.size}")
        out.writeInt(bytes.size)
        out.write(bytes)
        out.flush()
    }

    fun read(input: DataInputStream): Envelope {
        val len = input.readInt()
        if (len <= 0 || len > Limits.FRAME_MAX_BYTES) throw IOException("bad frame length: $len")
        val buf = ByteArray(len)
        input.readFully(buf)
        return Envelope.fromJson(JSONObject(String(buf, Charsets.UTF_8)))
    }
}
