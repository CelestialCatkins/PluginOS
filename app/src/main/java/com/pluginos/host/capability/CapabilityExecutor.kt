package com.pluginos.host.capability

import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.core.app.NotificationCompat
import com.pluginos.host.keepalive.KeepAliveService
import com.pluginos.shared.capability.Capability
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * 宿主能力实现（《开发者文档》§4.3 第 6 步：鉴权通过后转发到这里）。
 * 本类不做鉴权——调用方必须先过 PermissionGateway。
 */
class CapabilityExecutor(private val context: Context) {

    fun execute(pluginId: String, capabilityId: String, args: JSONObject): JSONObject = try {
        when (Capability.fromId(capabilityId)) {
            Capability.STORAGE_LOCAL_READ -> storageRead(pluginId, args)
            Capability.STORAGE_LOCAL_WRITE -> storageWrite(pluginId, args)
            Capability.NETWORK_HTTP -> http(pluginId, args)
            Capability.NOTIFICATION_POST -> notify(pluginId, args)
            Capability.CLIPBOARD_READ -> clipboardRead()
            Capability.CLIPBOARD_WRITE -> clipboardWrite(args)
            null -> error("unknown capability: $capabilityId")
        }
    } catch (e: Exception) {
        JSONObject().apply { put("ok", false); put("error", e.message ?: e.javaClass.simpleName) }
    }

    private fun ok(data: JSONObject = JSONObject()) = data.put("ok", true)

    // ---- 本地存储：插件只能访问自己的目录 ----
    private fun storageDir(pluginId: String) =
        File(context.filesDir, "plugin-data/$pluginId").apply { mkdirs() }

    private fun storageRead(pluginId: String, args: JSONObject): JSONObject {
        val key = sanitizeKey(args.getString("key"))
        val f = File(storageDir(pluginId), key)
        return ok(JSONObject().apply {
            put("value", if (f.exists()) f.readText() else JSONObject.NULL)
        })
    }

    private fun storageWrite(pluginId: String, args: JSONObject): JSONObject {
        val key = sanitizeKey(args.getString("key"))
        val value = args.optString("value")
        require(value.toByteArray().size <= 1024 * 1024) { "单条数据超过 1MB 上限" }
        File(storageDir(pluginId), key).writeText(value)
        return ok()
    }

    private fun sanitizeKey(key: String): String {
        require(key.matches(Regex("[A-Za-z0-9._-]{1,128}"))) { "非法存储键" }
        return key
    }

    // ---- 网络：宿主代理，限长限时 ----
    private fun http(pluginId: String, args: JSONObject): JSONObject {
        val url = args.getString("url")
        require(url.startsWith("https://") || url.startsWith("http://")) { "仅支持 http/https" }
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 5000
        conn.readTimeout = 5000
        conn.requestMethod = args.optString("method", "GET").uppercase()
        return try {
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            require(body.toByteArray().size <= 512 * 1024) { "响应超过 512KB 上限" }
            ok(JSONObject().apply {
                put("status", conn.responseCode)
                put("body", body)
            })
        } finally {
            conn.disconnect()
        }
    }

    // ---- 通知 ----
    private fun notify(pluginId: String, args: JSONObject): JSONObject {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val n = NotificationCompat.Builder(context, KeepAliveService.CHANNEL_ALERTS)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(args.optString("title", "插件通知"))
            .setContentText(args.optString("text", ""))
            .setAutoCancel(true)
            .build()
        nm.notify(pluginId.hashCode(), n)
        return ok()
    }

    // ---- 剪贴板 ----
    private fun clipboardRead(): JSONObject {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val text = cm.primaryClip?.takeIf { it.itemCount > 0 }
            ?.getItemAt(0)?.coerceToText(context)?.toString() ?: ""
        return ok(JSONObject().apply { put("text", text) })
    }

    private fun clipboardWrite(args: JSONObject): JSONObject {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("PluginOS", args.optString("text", "")))
        return ok()
    }
}
