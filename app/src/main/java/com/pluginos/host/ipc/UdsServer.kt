package com.pluginos.host.ipc

import android.net.LocalServerSocket
import android.net.LocalSocket
import android.util.Log
import com.pluginos.shared.protocol.Envelope
import com.pluginos.shared.protocol.FrameCodec
import com.pluginos.shared.protocol.MessageType
import com.pluginos.shared.protocol.NackReason
import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.concurrent.atomic.AtomicBoolean

/**
 * UDS 服务端（《开发者文档》§3.1 / §9 UdsServer.start）。
 * 抽象命名空间 socket；JSON + 4 字节长度前缀；废弃 Binder 直连。
 */
class UdsServer(private val handler: StateSyncHandler) {

    companion object {
        const val SOCKET_NAME = "pluginos.ipc.v1"
        private const val TAG = "UdsServer"
    }

    private var server: LocalServerSocket? = null
    private val running = AtomicBoolean(false)
    private val connections = mutableSetOf<LocalSocket>()

    fun start() {
        if (running.getAndSet(true)) return
        server = LocalServerSocket(SOCKET_NAME)
        Thread({ acceptLoop() }, "pluginos-uds-accept").apply { isDaemon = true }.start()
        Log.i(TAG, "UDS server started: $SOCKET_NAME")
    }

    fun stop() {
        running.set(false)
        runCatching { server?.close() }
        synchronized(connections) { connections.forEach { runCatching { it.close() } } }
    }

    private fun acceptLoop() {
        while (running.get()) {
            val client = try {
                server?.accept() ?: break
            } catch (e: Exception) {
                if (running.get()) Log.w(TAG, "accept failed", e)
                break
            }
            synchronized(connections) { connections.add(client) }
            Thread({ serve(client) }, "pluginos-uds-conn").apply { isDaemon = true }.start()
        }
    }

    private fun serve(client: LocalSocket) {
        try {
            val input = DataInputStream(client.inputStream.buffered())
            val output = DataOutputStream(client.outputStream.buffered())
            while (running.get()) {
                val env = FrameCodec.read(input)
                val response = try {
                    handler.onMessage(env)
                } catch (e: Exception) {
                    Log.e(TAG, "handle message failed", e)
                    Envelope(
                        type = MessageType.NACK, pluginId = env.pluginId,
                        seq = env.seq, reason = NackReason.PAYLOAD_INVALID
                    )
                }
                FrameCodec.write(output, response)
            }
        } catch (e: Exception) {
            // 连接断开属正常路径（插件停止/卸载）
            Log.d(TAG, "connection closed: ${e.message}")
        } finally {
            synchronized(connections) { connections.remove(client) }
            runCatching { client.close() }
        }
    }
}
