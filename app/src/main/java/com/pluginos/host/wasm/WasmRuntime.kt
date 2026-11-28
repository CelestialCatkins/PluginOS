package com.pluginos.host.wasm

import android.content.Context
import android.util.Log
import com.pluginos.shared.protocol.Limits
import java.io.File

/**
 * WASM 沙箱抽象（《开发者文档》§5 / §9 WasmRuntime.load/execute）。
 * 约束：无系统调用、单插件 64MB、单次执行 200ms、加载前签名校验（由 Installer 完成）。
 */
interface WasmRuntime {

    val name: String

    class ModuleHandle(val pluginId: String, internal val nativePtr: Long, val fromCache: Boolean)

    sealed class LoadResult {
        data class Ok(val handle: ModuleHandle) : LoadResult()
        data class Failed(val reason: String) : LoadResult()
    }

    sealed class ExecResult {
        data class Ok(val output: String) : ExecResult()
        data class Timeout(val elapsedMs: Long) : ExecResult()
        data class Failed(val reason: String) : ExecResult()
    }

    fun load(pluginId: String, wasmOrAot: ByteArray, cacheHit: Boolean): LoadResult
    fun execute(handle: ModuleHandle, function: String, arg: String): ExecResult
    fun unload(handle: ModuleHandle)
}

/**
 * WAMR 未编译进包时的回退运行时：
 * 仅校验 wasm 魔数并渲染插件 ui.json，不执行插件逻辑。
 * 用于无 NDK 环境的功能联调；正式验收必须启用 -Ppluginos.wamr=true。
 */
class StubWasmRuntime : WasmRuntime {
    override val name = "stub"

    override fun load(pluginId: String, wasmOrAot: ByteArray, cacheHit: Boolean): WasmRuntime.LoadResult {
        val isWasm = wasmOrAot.size >= 4 &&
            wasmOrAot[0] == 0x00.toByte() && wasmOrAot[1] == 0x61.toByte() &&
            wasmOrAot[2] == 0x73.toByte() && wasmOrAot[3] == 0x6D.toByte()
        val isAot = wasmOrAot.size >= 4 &&
            wasmOrAot[0] == 0x7F.toByte() && wasmOrAot[1] == 'E'.code.toByte() &&
            wasmOrAot[2] == 'L'.code.toByte() && wasmOrAot[3] == 'F'.code.toByte()
        return if (isWasm || isAot) {
            WasmRuntime.LoadResult.Ok(WasmRuntime.ModuleHandle(pluginId, 0L, cacheHit))
        } else {
            WasmRuntime.LoadResult.Failed("入口文件不是合法的 wasm/aot 模块")
        }
    }

    override fun execute(handle: WasmRuntime.ModuleHandle, function: String, arg: String): WasmRuntime.ExecResult =
        WasmRuntime.ExecResult.Ok("{\"stub\":true,\"function\":\"$function\"}")

    override fun unload(handle: WasmRuntime.ModuleHandle) {}
}

object WasmRuntimeFactory {
    fun create(context: Context): WasmRuntime = try {
        WamrBridge(context).also { Log.i("WasmRuntime", "WAMR native runtime active") }
    } catch (e: Throwable) {
        Log.w("WasmRuntime", "WAMR 不可用（${e.message}），回退 Stub 运行时", e)
        StubWasmRuntime()
    }
}
