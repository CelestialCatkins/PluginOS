package com.pluginos.host.pluginmanager

import com.pluginos.shared.protocol.Hashing
import java.io.File
import java.security.MessageDigest

/**
 * 插件包哈希签名校验（《开发者文档》§5.2-6 / §7）。
 *
 * 规范化算法（与 tools/plugin-pack/pack_plugin.py 严格一致）：
 * 1. 收集包内全部文件（排除 signature.sha256 本身），按相对路径字典序排序；
 * 2. 依次向 SHA-256 摘要写入：UTF-8(相对路径) + 0x00 + 文件字节 + 0x00；
 * 3. signature.sha256 内容为最终摘要的小写十六进制。
 */
object SignatureVerifier {

    private const val SIGNATURE_FILE = "signature.sha256"

    fun computeDigest(root: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        root.walkTopDown()
            .filter { it.isFile && it.name != SIGNATURE_FILE }
            .sortedBy { it.relativeTo(root).path.replace('\\', '/') }
            .forEach { f ->
                digest.update(f.relativeTo(root).path.replace('\\', '/').toByteArray(Charsets.UTF_8))
                digest.update(0)
                f.inputStream().use { input ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        digest.update(buf, 0, n)
                    }
                }
                digest.update(0)
            }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** 校验失败抛 ImportError.Exception(SIGNATURE_*)，绝不放行。 */
    fun verify(root: File) {
        val sig = File(root, SIGNATURE_FILE)
        if (!sig.exists()) throw ImportError.Exception(ImportError.SIGNATURE_MISSING)
        val expected = sig.readText().trim().lowercase()
        val actual = computeDigest(root)
        if (!expected.matches(Regex("[0-9a-f]{64}")) || expected != actual) {
            throw ImportError.Exception(ImportError.SIGNATURE_MISMATCH)
        }
    }

    fun sha256OfBytes(bytes: ByteArray): String = Hashing.sha256Hex(bytes)
}
