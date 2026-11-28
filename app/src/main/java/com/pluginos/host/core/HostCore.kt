package com.pluginos.host.core

import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import com.pluginos.host.R
import com.pluginos.host.capability.CapabilityExecutor
import com.pluginos.host.gateway.AuditLog
import com.pluginos.host.gateway.GrantStore
import com.pluginos.host.gateway.PermissionGateway
import com.pluginos.host.gateway.TokenService
import com.pluginos.host.ipc.StateSyncHandler
import com.pluginos.host.ipc.UdsServer
import com.pluginos.host.keepalive.KeepAliveService
import com.pluginos.host.launcher.LayoutEngine
import com.pluginos.host.launcher.ProjectManager
import com.pluginos.host.pluginmanager.PluginInstaller
import com.pluginos.host.pluginmanager.PluginManager
import com.pluginos.host.pluginmanager.PluginStatus
import com.pluginos.host.renderer.UiStateStore
import com.pluginos.host.wasm.PrecompileCache
import com.pluginos.host.wasm.WasmRuntimeFactory
import kotlinx.coroutines.flow.MutableSharedFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * 宿主核心装配：所有模块在此接线，插件输出唯一路径 = UDS → 网关 → 渲染。
 */
class HostCore(val context: Context) {

    val tokens = TokenService(context)
    val grants = GrantStore(context)
    val audit = AuditLog()
    val installer = PluginInstaller(context)
    val plugins = PluginManager(context, tokens, grants, installer)
    val projects = ProjectManager(context)
    val layout = LayoutEngine(projects)
    val uiStore = UiStateStore()
    val precompile = PrecompileCache(context)
    val wasm = WasmRuntimeFactory.create(context)
    val capabilities = CapabilityExecutor(context)

    val gateway = PermissionGateway(tokens, grants, audit, plugins) { pluginId, reason ->
        // 连续 3 次鉴权失败：token 已由网关吊销，这里停会话 + 更新状态 + 通知用户
        stopSession(pluginId)
        plugins.revokeToken(pluginId, reason)
        notifyUser("插件 token 已吊销", "${plugins.get(pluginId)?.name ?: pluginId}：$reason")
        messages.tryEmit("插件 ${plugins.get(pluginId)?.name ?: pluginId} 连续鉴权失败，token 已吊销")
    }

    private val handler = StateSyncHandler(gateway, plugins, uiStore, capabilities)
    val server = UdsServer(handler)

    private val sessions = ConcurrentHashMap<String, PluginSession>()

    /** UI 反馈事件（Snackbar），失败不静默。 */
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 32)

    init {
        plugins.onPluginStopped = { stopSession(it) }
        plugins.onPluginUninstalled = { pluginId ->
            uiStore.clear(pluginId)
            projects.removePluginEverywhere(pluginId)
            gateway.resetFailures(pluginId)
        }
    }

    fun start() {
        server.start()
        KeepAliveService.start(context)
    }

    fun isRunning(pluginId: String): Boolean = sessions.containsKey(pluginId)

    fun runPlugin(pluginId: String) {
        val record = plugins.get(pluginId) ?: return
        if (!record.enabled) {
            messages.tryEmit("插件已禁用，请先启用")
            return
        }
        if (tokens.isRevoked(pluginId)) {
            messages.tryEmit("插件 token 已吊销，请先重新授权")
            return
        }
        if (sessions.containsKey(pluginId)) return
        val session = PluginSession(this, pluginId)
        sessions[pluginId] = session
        session.start()
    }

    fun stopSession(pluginId: String) {
        sessions.remove(pluginId)?.stop()
    }

    fun resyncPlugin(pluginId: String) {
        val session = sessions[pluginId]
        if (session != null) session.resync() else runPlugin(pluginId)
    }

    fun sendEvent(pluginId: String, componentId: String) {
        sessions[pluginId]?.sendEvent(componentId)
    }

    /** 运行状态页「重启宿主恢复」：重启保活服务并重拉全部已启用插件。 */
    fun restartRuntime() {
        sessions.keys.toList().forEach { stopSession(it) }
        KeepAliveService.start(context)
        plugins.plugins.value
            .filter { it.enabled && !tokens.isRevoked(it.id) }
            .forEach { runPlugin(it.id) }
        messages.tryEmit("宿主运行环境已重启，正在恢复插件状态")
    }

    fun sessionOf(pluginId: String): PluginSession? = sessions[pluginId]

    fun notifyUser(title: String, text: String) {
        KeepAliveService.ensureChannels(context)
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.notify(
            (title + text).hashCode(),
            NotificationCompat.Builder(context, KeepAliveService.CHANNEL_ALERTS)
                .setSmallIcon(R.drawable.ic_logo)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .build()
        )
    }
}
