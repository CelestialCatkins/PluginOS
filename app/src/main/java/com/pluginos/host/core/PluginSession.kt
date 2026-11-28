package com.pluginos.host.core

import com.pluginos.host.wasm.WamrBridge
import com.pluginos.host.wasm.WasmRuntime
import com.pluginos.shared.protocol.Limits
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

/**
 * 单个插件的运行会话：
 * 加载 WASM（命中预编译缓存则跳过编译）→ 建立 UDS 通道 → 推送初始全量 UI
 * → 进入运行态。宿主重启后基于 lastSeq 续接序号并重发全量快照完成恢复。
 */
class PluginSession(private val core: HostCore, val pluginId: String) {

    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "plugin-session-$pluginId").apply { isDaemon = true }
    }
    private var channel: com.pluginos.host.ipc.PluginChannel? = null
    private var handle: WasmRuntime.ModuleHandle? = null

    @Volatile
    private var stopped = false

    fun start() {
        executor.execute {
            if (stopped) return@execute
            val record = core.plugins.get(pluginId) ?: return@execute
            val token = core.tokens.current(pluginId)
            if (token == null) {
                core.plugins.markError(pluginId, "token 已吊销，请在插件详情中重新授权")
                return@execute
            }

            val ch = com.pluginos.host.ipc.PluginChannel(pluginId, token, record.lastSeq) { reason ->
                core.plugins.markError(pluginId, reason)
                core.messages.tryEmit("插件 ${record.name} 异常：$reason")
            }
            try {
                ch.connect()
            } catch (e: Exception) {
                core.plugins.markError(pluginId, "UDS 通道建立失败：${e.message}")
                return@execute
            }
            channel = ch

            // 加载 WASM / AOT（预编译缓存命中则直接使用）
            val entry = File(record.dir, record.entry)
            val wasmBytes = runCatching { entry.readBytes() }.getOrNull()
            if (wasmBytes == null) {
                core.plugins.markError(pluginId, "入口文件读取失败")
                return@execute
            }
            val cachedAot = core.precompile.get(wasmBytes)
            when (val loaded = core.wasm.load(pluginId, cachedAot ?: wasmBytes, cachedAot != null)) {
                is WasmRuntime.LoadResult.Failed -> {
                    core.plugins.markError(pluginId, "WASM 加载失败：${loaded.reason}")
                    return@execute
                }
                is WasmRuntime.LoadResult.Ok -> handle = loaded.handle
            }

            // WAMR 模式：注册宿主函数回调，一切输出经 UDS → 网关
            (core.wasm as? WamrBridge)?.registerHandlers(
                pluginId,
                emit = { json ->
                    runCatching { ch.sendState(JSONObject(json)) }
                },
                capability = { reqJson ->
                    val req = JSONObject(reqJson)
                    val resp = ch.callCapability(
                        req.optString("capability"),
                        req.optJSONObject("args") ?: JSONObject()
                    )
                    (resp ?: JSONObject().apply { put("ok", false); put("error", "IPC_TIMEOUT") }).toString()
                }
            )

            // 初始 UI / 重启恢复：全量快照（mode=full）
            if (!pushInitialUi(ch, record.dir, record.uiFile)) return@execute

            // 初始化插件逻辑（Stub 运行时直接返回）
            handle?.let { h ->
                when (val r = core.wasm.execute(h, "plugin_init", "")) {
                    is WasmRuntime.ExecResult.Timeout -> {
                        core.plugins.markError(pluginId, "单次执行超过 ${Limits.EXEC_TIMEOUT_MS}ms，已中断")
                        return@execute
                    }
                    is WasmRuntime.ExecResult.Failed -> {
                        // MVP 允许纯 UI 插件（无 plugin_init 导出）
                        if (!r.reason.contains("not found")) {
                            core.plugins.markError(pluginId, "初始化失败：${r.reason}")
                            return@execute
                        }
                    }
                    else -> {}
                }
            }
            core.plugins.markRunning(pluginId)
        }
    }

    /** 重新同步：要求/重发全量状态（运行状态页「重新同步」入口）。 */
    fun resync() {
        executor.execute {
            val ch = channel ?: return@execute
            val record = core.plugins.get(pluginId) ?: return@execute
            pushInitialUi(ch, record.dir, record.uiFile)
        }
    }

    /** 宿主 UI 事件 → 插件（PLUGIN_EVENT 语义，经沙箱导出函数）。 */
    fun sendEvent(componentId: String) {
        executor.execute {
            val h = handle ?: return@execute
            when (val r = core.wasm.execute(h, "plugin_on_event", componentId.hashCode().toString())) {
                is WasmRuntime.ExecResult.Timeout ->
                    core.plugins.markError(pluginId, "事件处理超过 ${Limits.EXEC_TIMEOUT_MS}ms，已中断")
                else -> {}
            }
        }
    }

    fun stop() {
        stopped = true
        channel?.close()
        channel = null
        handle?.let { core.wasm.unload(it) }
        handle = null
        (core.wasm as? WamrBridge)?.unregisterHandlers(pluginId)
        executor.shutdown()
    }

    private fun pushInitialUi(
        ch: com.pluginos.host.ipc.PluginChannel,
        dir: String,
        uiFile: String?
    ): Boolean {
        val file = uiFile?.let { File(dir, it) }
        if (file == null || !file.exists()) return true // 无初始 UI 的纯逻辑插件
        val tree = runCatching { JSONObject(file.readText()) }.getOrNull()
        if (tree == null) {
            core.plugins.markError(pluginId, "ui.json 解析失败")
            return false
        }
        val payload = JSONObject().apply { put("mode", "full"); put("tree", tree) }
        return ch.sendState(payload)
    }
}
