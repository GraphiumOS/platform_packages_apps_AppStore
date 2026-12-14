package app.grapheneos.apps.util

import android.net.Network
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.ProtocolException
import java.net.URL
import java.security.GeneralSecurityException
import javax.net.ssl.HttpsURLConnection
import org.grapheneos.tls.ModernTLSSocketFactory

private val tlsSocketFactory = ModernTLSSocketFactory()

private fun isPrivateLanHost(host: String): Boolean {
    val addr = InetAddress.getByName(host)
    if (addr.isLoopbackAddress || addr.isSiteLocalAddress || addr.isLinkLocalAddress) {
        return true
    }
    // Carrier-grade NAT / local overlay 100.64.0.0/10
    if (addr is Inet4Address) {
        val b0 = addr.address[0].toInt() and 0xFF
        val b1 = addr.address[1].toInt() and 0xFF
        if (b0 == 100 && (b1 and 0xC0) == 64) {
            return true
        }
    }
    return false
}

fun openConnection(network: Network?, urlString: String, configure: HttpURLConnection.() -> Unit): ScopedHttpConnection {
    val url = URL(urlString)
    val rawConn = if (network != null) {
        network.openConnection(url)
    } else {
        url.openConnection()
    }

    val connection: HttpURLConnection = when {
        url.protocol.equals("https", ignoreCase = true) -> {
            (rawConn as HttpsURLConnection).apply {
                sslSocketFactory = tlsSocketFactory
            }
        }
        url.protocol.equals("http", ignoreCase = true) -> {
            if (!isPrivateLanHost(url.host)) {
                throw GeneralSecurityException(
                    "Cleartext HTTP is only allowed for private LAN hosts; use HTTPS for ${url.host}"
                )
            }
            rawConn as HttpURLConnection
        }
        else -> throw GeneralSecurityException("Unsupported URL scheme: ${url.protocol}")
    }

    connection.apply {
        connectTimeout = 10_000
        readTimeout = 30_000
    }

    connection.configure()
    connection.connect()
    return ScopedHttpConnection(connection)
}

class ScopedHttpConnection(val v: HttpURLConnection) : AutoCloseable {
    override fun close() {
        v.disconnect()
    }
}

fun throwResponseCodeException(conn: HttpURLConnection): Nothing {
    throw ProtocolException("Unexpected HTTP response: ${conn.responseCode} ${conn.responseMessage}, when connecting to ${conn.url}")
}
