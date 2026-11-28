package com.pluginos.host.pluginmanager

import android.content.Context
import com.pluginos.shared.capability.Capability
import com.pluginos.shared.protocol.Limits
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * 离线插件导入（《开发者文档》§5.3 / §7 加载规则）：
 * 解包 → 校验签名哈希 → 校验 manifest（ID 唯一 / 能力合法 / 宿主版本）→ 落盘。
 * token 签发由 PluginManager 在启用时完成。
 */
class PluginInstaller(private val context: Context) {

    val pluginsRoot: File = File(context.filesDir, "plugins").apply { mkdirs() }

    fun import(zipStream: InputStream, existingIds: Set<String>): InstalledPlugin {
        val staging = File(context.cacheDir, "import-${System.nanoTime()}").apply { mkdirs() }
        try {
            unzipSafely(zipStream, staging)
            SignatureVerifier.verify(staging)

            val manifestFile = File(staging, "manifest.json")
            if (!manifestFile.exists()) throw ImportError.Exception(ImportError.MANIFEST_INVALID)
            val manifest = runCatching { PluginManifest.parse(manifestFile.readText()) }
                .getOrElse { throw ImportError.Exception(ImportError.MANIFEST_INVALID) }

            if (manifest.id in existingIds) throw ImportError.Exception(ImportError.ID_CONFLICT)
            if (compareVersion(manifest.minHostVersion, Limits.HOST_VERSION) > 0) {
                throw ImportError.Exception(ImportError.HOST_VERSION_TOO_LOW)
            }
            if (manifest.capabilities.any { !Capability.isValid(it) }) {
                throw ImportError.Exception(ImportError.CAPABILITY_INVALID)
            }
            if (!File(staging, manifest.entry).exists()) {
                throw ImportError.Exception(ImportError.ENTRY_MISSING)
            }

            val target = File(pluginsRoot, manifest.id)
            if (target.exists()) target.deleteRecursively()
            if (!staging.renameTo(target)) {
                staging.copyRecursively(target, overwrite = true)
                staging.deleteRecursively()
            }
            return InstalledPlugin(
                id = manifest.id,
                name = manifest.name,
                version = manifest.version,
                entry = manifest.entry,
                minHostVersion = manifest.minHostVersion,
                capabilities = manifest.capabilities,
                uiFile = manifest.ui,
                dir = target.absolutePath
            )
        } catch (e: ImportError.Exception) {
            staging.deleteRecursively()
            throw e
        } catch (e: Exception) {
            staging.deleteRecursively()
            throw ImportError.Exception(ImportError.PACKAGE_CORRUPT)
        }
    }

    /** 防 zip-slip：所有条目必须落在目标目录内。 */
    private fun unzipSafely(stream: InputStream, targetDir: File) {
        val canonicalRoot = targetDir.canonicalPath + File.separator
        ZipInputStream(stream.buffered()).use { zis ->
            var entry = zis.nextEntry
            var count = 0
            while (entry != null) {
                if (++count > 4096) throw ImportError.Exception(ImportError.PACKAGE_CORRUPT)
                val out = File(targetDir, entry.name)
                if (!out.canonicalPath.startsWith(canonicalRoot)) {
                    throw ImportError.Exception(ImportError.PACKAGE_CORRUPT)
                }
                if (entry.isDirectory) {
                    out.mkdirs()
                } else {
                    out.parentFile?.mkdirs()
                    out.outputStream().use { zis.copyTo(it, 64 * 1024) }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
    }

    companion object {
        /** 简单语义化版本比较：a>b 返回正数。 */
        fun compareVersion(a: String, b: String): Int {
            val pa = a.split(".").map { it.toIntOrNull() ?: 0 }
            val pb = b.split(".").map { it.toIntOrNull() ?: 0 }
            for (i in 0 until maxOf(pa.size, pb.size)) {
                val d = (pa.getOrElse(i) { 0 }) - (pb.getOrElse(i) { 0 })
                if (d != 0) return d
            }
            return 0
        }
    }
}
