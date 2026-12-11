package com.jiangood.mytube.cast

import android.content.Context
import android.net.wifi.WifiManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException

/**
 * Finds DLNA media renderers with an SSDP `M-SEARCH` multicast probe and
 * resolves each response through its UPnP description document.
 */
internal class DlnaDiscovery(
    private val context: Context,
    private val client: DlnaClient,
) {

    suspend fun discover(): List<CastDevice> = withContext(Dispatchers.IO) {
        val lock = acquireMulticastLock()
        try {
            val locations = search()
            if (locations.isEmpty()) {
                return@withContext emptyList()
            }
            coroutineScope {
                locations.map { location ->
                    async {
                        val xml = client.fetchDescription(location) ?: return@async null
                        parseDeviceDescription(xml, location)
                    }
                }.awaitAll()
            }
                .filterNotNull()
                .distinctBy { it.id }
                .sortedBy { it.name.lowercase() }
        } finally {
            runCatching { lock?.release() }
        }
    }

    private fun search(): Set<String> {
        val locations = LinkedHashSet<String>()
        DatagramSocket().use { socket ->
            runCatching {
                socket.broadcast = true
                socket.soTimeout = 400
            }
            val group = InetAddress.getByName(MULTICAST_ADDRESS)
            val payloads = SEARCH_TARGETS.map { target ->
                val bytes = searchRequest(target).toByteArray(Charsets.UTF_8)
                DatagramPacket(bytes, bytes.size, group, SSDP_PORT)
            }
            val deadline = System.currentTimeMillis() + SEARCH_TIMEOUT_MS
            var nextSend = 0L
            while (System.currentTimeMillis() < deadline && locations.size < MAX_LOCATIONS) {
                val now = System.currentTimeMillis()
                if (now >= nextSend) {
                    payloads.forEach { packet -> runCatching { socket.send(packet) } }
                    nextSend = now + 300
                }
                val buffer = ByteArray(2048)
                val response = DatagramPacket(buffer, buffer.size)
                try {
                    socket.receive(response)
                } catch (timeout: SocketTimeoutException) {
                    continue
                }
                val text = String(response.data, 0, response.length, Charsets.UTF_8)
                parseSsdpLocation(text)?.let(locations::add)
            }
        }
        return locations
    }

    private fun acquireMulticastLock(): WifiManager.MulticastLock? {
        // Some Android builds drop multicast traffic without this lock.
        val wifi = context.applicationContext
            .getSystemService(Context.WIFI_SERVICE) as? WifiManager
            ?: return null
        return runCatching {
            wifi.createMulticastLock("mytube-dlna").apply {
                setReferenceCounted(false)
                acquire()
            }
        }.getOrNull()
    }

    private fun searchRequest(target: String): String = buildString {
        append("M-SEARCH * HTTP/1.1\r\n")
        append("HOST: ").append(MULTICAST_ADDRESS).append(':').append(SSDP_PORT).append("\r\n")
        append("MAN: \"ssdp:discover\"\r\n")
        append("MX: 2\r\n")
        append("ST: ").append(target).append("\r\n")
        append("USER-AGENT: Android/MyTube\r\n\r\n")
    }

    private companion object {
        const val MULTICAST_ADDRESS = "239.255.255.250"
        const val SSDP_PORT = 1900
        const val SEARCH_TIMEOUT_MS = 4_000L
        const val MAX_LOCATIONS = 32
        val SEARCH_TARGETS = listOf(
            "urn:schemas-upnp-org:device:MediaRenderer:1",
            "ssdp:all",
        )
    }
}
