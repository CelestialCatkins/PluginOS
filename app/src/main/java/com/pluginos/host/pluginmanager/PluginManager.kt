package com.pluginos.host.pluginmanager

import android.content.Context
import com.pluginos.host.gateway.GrantStore
import com.pluginos.host.gateway.PluginRegistryView
import com.pluginos.host.gateway.TokenService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import java.io.File
import java.io.InputStream

/**
 * 离线插件管理（《开发者文档》§9）：
 * PluginManager.enable / disable / uninstall；导入委托 PluginInstaller。
 * 注册表持久化到 filesDir/plugins/registry.json（含 lastSeq，供重启恢复）。
 */
class PluginManager(
    context: Context,
    private val tokens: TokenService,
    private val grants: GrantStore,
    private val installer: PluginInstaller
) : PluginRegistryView {

    private val registryFile = File(context.filesDir, "plugins/registry.json")
    private val lock = Any()

    private val _plugins = MutableStateFlow<List<InstalledPlugin>>(emptyList())
    val plugins: StateFlow<List<InstalledPlugin>> = _plugins

    /** 由 HostCore 注入：停止会话 / 清理缓存与画布卡片。 */
    var onPluginStopped: (String) -> Unit = {}
    var onPluginUninstalled: (String) -> Unit = {}
    var onTokenAutoRevoked: (String, String) -> Unit = { _, _ -> }

    init {
        if (registryFile.exists()) {
            runCatching {
                val arr = JSONArray(registryFile.readText())
                val list = (0 until arr.length()).map { InstalledPlugin.fromJson(arr.getJSONObject(it)) }
                // 宿主重启：运行态回落为 IDLE，等待恢复流程重新拉起
                _plugins.value = list.map {
                    if (it.status == PluginStatus.RUNNING) it.copy(status = PluginStatus.IDLE) else it
                }
            }
        }
    }

    fun get(pluginId: String): InstalledPlugin? = _plugins.value.firstOrNull { it.id == pluginId }

    // ---- PluginRegistryView ----
    override fun exists(pluginId: String): Boolean = get(pluginId) != null
    override fun isEnabled(pluginId: String): Boolean = get(pluginId)?.enabled == true
    override fun declaredCapabilities(pluginId: String): Set<String> =
        get(pluginId)?.capabilities?.toSet() ?: emptySet()

    /** 导入：校验通过后签发 token（《开发者文档》§5.3）。 */
    fun importPackage(zipStream: InputStream): InstalledPlugin {
        val installed = installer.import(zipStream, _plugins.value.map { it.id }.toSet())
        tokens.issue(installed.id)
        synchronized(lock) {
            _plugins.update { it + installed }
            persist()
        }
        return installed
    }

    fun enable(pluginId: String) = mutate(pluginId) { p ->
        if (tokens.current(pluginId) == null && !tokens.isRevoked(pluginId)) tokens.issue(pluginId)
        p.copy(enabled = true, status = PluginStatus.IDLE, statusDetail = "")
    }

    fun disable(pluginId: String) {
        onPluginStopped(pluginId)
        mutate(pluginId) { it.copy(enabled = false, status = PluginStatus.DISABLED, statusDetail = "") }
    }

    /** 卸载：清理插件包、缓存与 token（《开发者文档》§5.3 生命周期终点）。 */
    fun uninstall(pluginId: String) {
        onPluginStopped(pluginId)
        val p = get(pluginId) ?: return
        File(p.dir).deleteRecursively()
        tokens.remove(pluginId)
        grants.revokeAll(pluginId)
        synchronized(lock) {
            _plugins.update { list -> list.filter { it.id != pluginId } }
            persist()
        }
        onPluginUninstalled(pluginId)
    }

    /** 用户手动吊销 token：吊销后所有请求 AUTH_DENIED。 */
    fun revokeToken(pluginId: String, reason: String) {
        tokens.revoke(pluginId, reason)
        onPluginStopped(pluginId)
        mutate(pluginId) { it.copy(status = PluginStatus.REVOKED, statusDetail = reason) }
    }

    /** 重新授权：确认插件可信后重新签发 token 并复位失败计数。 */
    fun reauthorize(pluginId: String): String {
        val token = tokens.issue(pluginId)
        mutate(pluginId) { it.copy(enabled = true, status = PluginStatus.IDLE, statusDetail = "") }
        return token
    }

    fun updateLastSeq(pluginId: String, seq: Long) = mutate(pluginId) { it.copy(lastSeq = seq) }

    fun markRunning(pluginId: String) = mutate(pluginId) {
        it.copy(status = PluginStatus.RUNNING, statusDetail = "")
    }

    fun markError(pluginId: String, detail: String) {
        onPluginStopped(pluginId)
        mutate(pluginId) { it.copy(status = PluginStatus.ERROR, statusDetail = detail) }
    }

    private fun mutate(pluginId: String, transform: (InstalledPlugin) -> InstalledPlugin) {
        synchronized(lock) {
            _plugins.update { list ->
                list.map { if (it.id == pluginId) transform(it) else it }
            }
            persist()
        }
    }

    private fun persist() {
        registryFile.parentFile?.mkdirs()
        val arr = JSONArray()
        _plugins.value.forEach { arr.put(it.toJson()) }
        registryFile.writeText(arr.toString())
    }
}
