package com.example.engine

import java.net.InetSocketAddress
import java.net.Socket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class PingSample(
    val host: String,
    val latencyMs: Int?,
    val timestampMs: Long = System.currentTimeMillis()
)

class NetworkPingEngine {

    suspend fun measureLatency(
        host: String = "1.1.1.1",
        port: Int = 443,
        timeoutMs: Int = 2000
    ): PingSample = withContext(Dispatchers.IO) {
        val startNs = System.nanoTime()
        val success = runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
            }
            true
        }.getOrDefault(false)

        if (!success) {
            // Fallback to Google DNS port 53 if 443 is blocked
            val fallbackStart = System.nanoTime()
            val fallbackOk = runCatching {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress("8.8.8.8", 53), timeoutMs)
                }
                true
            }.getOrDefault(false)

            val fallbackElapsed = ((System.nanoTime() - fallbackStart) / 1_000_000L).toInt()
            return@withContext PingSample(
                host = if (fallbackOk) "8.8.8.8" else host,
                latencyMs = if (fallbackOk) fallbackElapsed.coerceAtLeast(1) else null
            )
        }

        val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).toInt().coerceAtLeast(1)
        PingSample(host = host, latencyMs = elapsedMs)
    }
}
