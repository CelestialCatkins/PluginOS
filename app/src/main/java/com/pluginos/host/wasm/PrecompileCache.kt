package com.pluginos.host.wasm

import android.content.Context
import com.pluginos.shared.protocol.Hashing
import java.io.File

/**
 * AOT 预编译缓存（《开发者文档》§5.2-5 / §9 PrecompileCache.get）。
 * key = sha256(wasm 字节)；命中则跳过编译直接加载。
 * .aot 产物可由 tools/wasm-precompile/precompile.sh（wamrc）离线生成后放入插件包，
 * 首次加载时导入缓存目录。
 */
class PrecompileCache(context: Context) {

    private val dir = File(context.cacheDir, "aot").apply { mkdirs() }

    fun keyOf(wasm: ByteArray): String = Hashing.sha256Hex(wasm)

    fun get(wasm: ByteArray): ByteArray? {
        val f = File(dir, keyOf(wasm) + ".aot")
        return if (f.exists()) f.readBytes() else null
    }

    fun put(wasm: ByteArray, aot: ByteArray) {
        File(dir, keyOf(wasm) + ".aot").writeBytes(aot)
    }

    /** 卸载插件时清理其缓存产物。 */
    fun evict(wasm: ByteArray) {
        File(dir, keyOf(wasm) + ".aot").delete()
    }

    fun clearAll() = dir.listFiles()?.forEach { it.delete() }
}
