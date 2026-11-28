package com.pluginos.host.wasm

import android.content.Context
import android.util.Log
import com.pluginos.shared.protocol.Limits
import org.json.JSONObject

/**
 * WAMR JNI 桥（《开发者文档》§5.1：MVP 主运行时 WAMR，AOT 模式）。
 * 原生实现见 app/src/main/cpp/wasm_jni.cpp；
 * 构建开关：-Ppluginos.wamr=true（先执行 tools/wasm-precompile/fetch_wamr.sh）。
 *
 * 插件 WASM 通过宿主导入函数 host_emit_state / host_call_capability 输出，
 * 回调统一转发到 PluginChannel → UDS → 权限网关，插件无法绕过网关。
 */
class WamrBridge(private val context: Context) : WasmRuntime {

    init {
        System.loadLibrary("pluginos_wamr")
        nativeInit()
    }

    override val name = "wamr-aot"

    /** pluginId -> 输出回调（由 HostCore 的 PluginSession 注册）。 */
    private val emitHandlers = mutableMapOf<String, (String) -> Unit>()
    private val capabilityHandlers = mutableMapOf<String, (String) -> String>()

    fun registerHandlers(
        pluginId: String,
        emit: (String) -> Unit,
        capability: (String) -> String
    ) {
        synchronized(emitHandlers) {
            emitHandlers[pluginId] = emit
            capabilityHandlers[pluginId] = capability
        }
    }

    fun unregisterHandlers(pluginId: String) {
        synchronized(emitHandlers) {
            emitHandlers.remove(pluginId)
            capabilityHandlers.remove(pluginId)
        }
    }

    override fun load(pluginId: String, wasmOrAot: ByteArray, cacheHit: Boolean): WasmRuntime.LoadResult {
        val err = ByteArray(256)
        val ptr = nativeLoad(wasmOrAot, Limits.MEMORY_MAX_BYTES, err)
        return if (ptr != 0L) {
            WasmRuntime.LoadResult.Ok(WasmRuntime.ModuleHandle(pluginId, ptr, cacheHit))
        } else {
            WasmRuntime.LoadResult.Failed(String(err).trim { it <= ' ' || it.code == 0 })
        }
    }

    override fun execute(handle: WasmRuntime.ModuleHandle, function: String, arg: String): WasmRuntime.ExecResult {
        val start = System.nanoTime()
        val result = nativeCall(handle.nativePtr, handle.pluginId, function, arg, Limits.EXEC_TIMEOUT_MS)
        val elapsed = (System.nanoTime() - start) / 1_000_000
        return when {
            result == null -> WasmRuntime.ExecResult.Failed("执行失败")
            result.startsWith("__TIMEOUT__") -> WasmRuntime.ExecResult.Timeout(elapsed)
            else -> WasmRuntime.ExecResult.Ok(result)
        }
    }

    override fun unload(handle: WasmRuntime.ModuleHandle) {
        if (handle.nativePtr != 0L) nativeUnload(handle.nativePtr)
    }

    // ---- 原生侧回调（JNI 反调）----

    @Suppress("unused")
    private fun onEmitState(pluginId: String, json: String) {
        val handler = synchronized(emitHandlers) { emitHandlers[pluginId] }
        if (handler == null) {
            Log.w("WamrBridge", "no emit handler for $pluginId")
            return
        }
        handler(json)
    }

    @Suppress("unused")
    private fun onCallCapability(pluginId: String, requestJson: String): String {
        val handler = synchronized(capabilityHandlers) { capabilityHandlers[pluginId] }
            ?: return JSONObject().apply { put("ok", false); put("error", "NO_HANDLER") }.toString()
        return handler(requestJson)
    }

    private external fun nativeInit()
    private external fun nativeLoad(module: ByteArray, memoryMax: Long, errBuf: ByteArray): Long
    private external fun nativeCall(ptr: Long, pluginId: String, function: String, arg: String, timeoutMs: Long): String?
    private external fun nativeUnload(ptr: Long)
}
