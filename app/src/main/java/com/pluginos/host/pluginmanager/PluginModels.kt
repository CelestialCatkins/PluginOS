package com.pluginos.host.pluginmanager

import org.json.JSONArray
import org.json.JSONObject

enum class PluginStatus { IDLE, RUNNING, DISABLED, ERROR, REVOKED }

/** 已安装插件的宿主侧记录。lastSeq 持久化，用于宿主重启后的状态恢复。 */
data class InstalledPlugin(
    val id: String,
    val name: String,
    val version: String,
    val entry: String,
    val minHostVersion: String,
    val capabilities: List<String>,
    val uiFile: String?,
    val dir: String,
    val enabled: Boolean = true,
    val status: PluginStatus = PluginStatus.IDLE,
    val statusDetail: String = "",
    val lastSeq: Long = 0L
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("name", name); put("version", version)
        put("entry", entry); put("minHostVersion", minHostVersion)
        put("capabilities", JSONArray(capabilities))
        put("ui", uiFile ?: JSONObject.NULL)
        put("dir", dir)
        put("enabled", enabled)
        put("status", status.name)
        put("statusDetail", statusDetail)
        put("lastSeq", lastSeq)
    }

    companion object {
        fun fromJson(o: JSONObject): InstalledPlugin = InstalledPlugin(
            id = o.getString("id"),
            name = o.getString("name"),
            version = o.getString("version"),
            entry = o.getString("entry"),
            minHostVersion = o.optString("minHostVersion", "1.0.0"),
            capabilities = o.optJSONArray("capabilities")?.let { arr ->
                (0 until arr.length()).map { arr.getString(it) }
            } ?: emptyList(),
            uiFile = o.optString("ui").ifEmpty { null },
            dir = o.getString("dir"),
            enabled = o.optBoolean("enabled", true),
            status = runCatching { PluginStatus.valueOf(o.optString("status", "IDLE")) }
                .getOrDefault(PluginStatus.IDLE),
            statusDetail = o.optString("statusDetail", ""),
            lastSeq = o.optLong("lastSeq", 0L)
        )
    }
}

/** 插件包 manifest（《开发者文档》§7）。 */
data class PluginManifest(
    val id: String,
    val name: String,
    val version: String,
    val entry: String,
    val minHostVersion: String,
    val capabilities: List<String>,
    val ui: String?
) {
    companion object {
        fun parse(text: String): PluginManifest {
            val o = JSONObject(text)
            val id = o.getString("id")
            require(id.matches(Regex("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+"))) {
                "manifest.id 必须是反域名格式"
            }
            val caps = o.optJSONArray("capabilities")?.let { arr ->
                (0 until arr.length()).map { arr.getString(it) }
            } ?: emptyList()
            return PluginManifest(
                id = id,
                name = o.getString("name"),
                version = o.getString("version"),
                entry = o.getString("entry"),
                minHostVersion = o.optString("minHostVersion", "1.0.0"),
                capabilities = caps,
                ui = o.optString("ui").ifEmpty { null }
            )
        }
    }
}

/** 导入失败原因，UI 必须给出具体原因（《界面设计》§4.3-4）。 */
enum class ImportError(val message: String) {
    PACKAGE_CORRUPT("插件包损坏或不是有效的 zip，请换用完整插件包"),
    MANIFEST_INVALID("manifest 缺失或格式错误，请联系插件作者"),
    SIGNATURE_MISSING("缺少 signature.sha256，拒绝加载"),
    SIGNATURE_MISMATCH("签名哈希校验失败，请换用可信来源的插件包"),
    ID_CONFLICT("插件 ID 与已安装插件冲突，请先卸载旧版本"),
    HOST_VERSION_TOO_LOW("宿主版本低于插件要求，请升级宿主"),
    CAPABILITY_INVALID("能力声明不合法，包含未定义能力"),
    ENTRY_MISSING("入口文件缺失，插件包不完整");

    class Exception(val error: ImportError) : RuntimeException(error.message)
}
