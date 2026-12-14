package app.grapheneos.apps.core

import android.os.Build
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.SocketTimeoutException

object GraphiumLanDiscovery {
    private const val DISCOVERY_PORT = 48501
    private const val TIMEOUT_MS = 1200

    fun discoverBaseUrl(): String? {
        val probe = "GRAPHIUM_APPS_DISCOVER\n${Build.DEVICE}\n${Build.VERSION.INCREMENTAL}\n"
            .toByteArray(Charsets.UTF_8)

        val broadcastTargets = LinkedHashSet<InetAddress>()
        runCatching {
            val ifaces = NetworkInterface.getNetworkInterfaces()
            while (ifaces != null && ifaces.hasMoreElements()) {
                val iface = ifaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                for (addr in iface.interfaceAddresses) {
                    val bcast = addr.broadcast
                    if (bcast is Inet4Address) {
                        broadcastTargets.add(bcast)
                    }
                }
            }
        }
        runCatching { broadcastTargets.add(InetAddress.getByName("255.255.255.255")) }

        return runCatching {
            DatagramSocket().use { socket ->
                socket.broadcast = true
                socket.soTimeout = TIMEOUT_MS

                for (target in broadcastTargets) {
                    runCatching {
                        socket.send(DatagramPacket(probe, probe.size, target, DISCOVERY_PORT))
                    }
                }

                val buf = ByteArray(1024)
                val deadline = System.currentTimeMillis() + TIMEOUT_MS
                while (System.currentTimeMillis() < deadline) {
                    val reply = DatagramPacket(buf, buf.size)
                    try {
                        socket.receive(reply)
                    } catch (_: SocketTimeoutException) {
                        break
                    }
                    val lines = String(reply.data, 0, reply.length, Charsets.UTF_8).lines()
                    if (lines.firstOrNull()?.trim() != "GRAPHIUM_APPS_OFFER") continue
                    val map = lines.drop(1).mapNotNull { line ->
                        val idx = line.indexOf('=')
                        if (idx > 0) line.substring(0, idx).trim() to line.substring(idx + 1).trim()
                        else null
                    }.toMap()
                    val port = map["port"]?.toIntOrNull() ?: continue
                    val host = reply.address.hostAddress ?: continue
                    return@use "http://$host:$port"
                }
                null
            }
        }.getOrNull()
    }
}
