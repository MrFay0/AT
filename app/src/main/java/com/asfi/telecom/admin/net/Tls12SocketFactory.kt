package com.asfi.telecom.admin.net

import android.os.Build
import java.net.InetAddress
import java.net.Socket
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Enables TLSv1.2, modern ECDHE/AEAD cipher suites, and SNI hostname signaling on
 * Android 4.1.2 - 5.0 (API 16-21), where OpenSSL leaves TLS 1.2 and/or modern GCM
 * ciphers disabled by default on SSLSocket instances.
 */
class Tls12SocketFactory(private val delegate: SSLSocketFactory) : SSLSocketFactory() {

    override fun getDefaultCipherSuites(): Array<String> = delegate.defaultCipherSuites
    override fun getSupportedCipherSuites(): Array<String> = delegate.supportedCipherSuites

    override fun createSocket(s: Socket?, host: String?, port: Int, autoClose: Boolean): Socket =
        enableTls(delegate.createSocket(s, host, port, autoClose), host)

    override fun createSocket(host: String?, port: Int): Socket =
        enableTls(delegate.createSocket(host, port), host)

    override fun createSocket(host: String?, port: Int, localHost: InetAddress?, localPort: Int): Socket =
        enableTls(delegate.createSocket(host, port, localHost, localPort), host)

    override fun createSocket(host: InetAddress?, port: Int): Socket =
        enableTls(delegate.createSocket(host, port), host?.hostName)

    override fun createSocket(address: InetAddress?, port: Int, localAddress: InetAddress?, localPort: Int): Socket =
        enableTls(delegate.createSocket(address, port, localAddress, localPort), address?.hostName)

    private fun enableTls(socket: Socket, host: String?): Socket {
        if (socket is SSLSocket) {
            // 1. Force TLS 1.2 (avoid offering legacy SSLv3/TLSv1.0 to modern servers like GitHub)
            try {
                val supported = socket.supportedProtocols.toSet()
                val desired = ArrayList<String>()
                if ("TLSv1.3" in supported) desired.add("TLSv1.3")
                if ("TLSv1.2" in supported) desired.add("TLSv1.2")
                if (desired.isEmpty() && "TLSv1.1" in supported) desired.add("TLSv1.1")
                if (desired.isEmpty() && "TLSv1" in supported) desired.add("TLSv1")
                if (desired.isNotEmpty()) {
                    socket.enabledProtocols = desired.toTypedArray()
                }
            } catch (_: Throwable) {
            }

            // 2. Enable all supported modern ECDHE / AES-GCM / ChaCha20 / SHA256+ cipher suites
            //    ahead of default ciphers so Android 4.1.2 can overlap GitHub & Google TLS 1.2 requirements.
            try {
                val supportedSuites = socket.supportedCipherSuites
                val supportedSet = supportedSuites.toSet()
                val merged = LinkedHashSet<String>()

                for (suite in PREFERRED_CIPHERS) {
                    if (suite in supportedSet) merged.add(suite)
                }
                for (suite in supportedSuites) {
                    if (isModernSafeSuite(suite)) merged.add(suite)
                }
                for (suite in socket.enabledCipherSuites) {
                    if (!suite.contains("SSLv3", ignoreCase = true) &&
                        !suite.contains("NULL", ignoreCase = true) &&
                        !suite.contains("EXPORT", ignoreCase = true) &&
                        !suite.contains("RC4", ignoreCase = true) &&
                        !suite.contains("DES", ignoreCase = true) &&
                        !suite.contains("MD5", ignoreCase = true)
                    ) {
                        merged.add(suite)
                    }
                }
                if (merged.isNotEmpty()) {
                    socket.enabledCipherSuites = merged.toTypedArray()
                }
            } catch (_: Throwable) {
            }

            // 3. Explicitly signal SNI hostname & session tickets on legacy OpenSSLSocketImpl (API 16-19)
            if (!host.isNullOrBlank()) {
                try {
                    val m = socket.javaClass.getMethod("setHostname", String::class.java)
                    m.invoke(socket, host)
                } catch (_: Throwable) {
                }
                try {
                    val st = socket.javaClass.getMethod("setUseSessionTickets", Boolean::class.javaPrimitiveType)
                    st.invoke(socket, true)
                } catch (_: Throwable) {
                }
            }
        }
        return socket
    }

    private fun isModernSafeSuite(suite: String): Boolean {
        if (suite.contains("NULL", ignoreCase = true) ||
            suite.contains("EXPORT", ignoreCase = true) ||
            suite.contains("ANON", ignoreCase = true) ||
            suite.contains("RC4", ignoreCase = true) ||
            suite.contains("DES", ignoreCase = true) ||
            suite.contains("MD5", ignoreCase = true)
        ) return false
        return suite.startsWith("TLS_ECDHE_") ||
            suite.startsWith("TLS_CHACHA20_") ||
            suite.contains("_GCM_") ||
            suite.contains("CHACHA20")
    }

    companion object {
        private val PREFERRED_CIPHERS = arrayOf(
            "TLS_ECDHE_ECDSA_WITH_AES_128_GCM_SHA256",
            "TLS_ECDHE_RSA_WITH_AES_128_GCM_SHA256",
            "TLS_ECDHE_ECDSA_WITH_AES_256_GCM_SHA384",
            "TLS_ECDHE_RSA_WITH_AES_256_GCM_SHA384",
            "TLS_ECDHE_ECDSA_WITH_CHACHA20_POLY1305_SHA256",
            "TLS_ECDHE_RSA_WITH_CHACHA20_POLY1305_SHA256",
            "TLS_ECDHE_ECDSA_WITH_AES_128_CBC_SHA256",
            "TLS_ECDHE_RSA_WITH_AES_128_CBC_SHA256",
            "TLS_ECDHE_ECDSA_WITH_AES_256_CBC_SHA384",
            "TLS_ECDHE_RSA_WITH_AES_256_CBC_SHA384",
            "TLS_ECDHE_ECDSA_WITH_AES_128_CBC_SHA",
            "TLS_ECDHE_RSA_WITH_AES_128_CBC_SHA",
            "TLS_ECDHE_ECDSA_WITH_AES_256_CBC_SHA",
            "TLS_ECDHE_RSA_WITH_AES_256_CBC_SHA",
            "TLS_DHE_RSA_WITH_AES_128_GCM_SHA256",
            "TLS_DHE_RSA_WITH_AES_256_GCM_SHA384",
            "TLS_RSA_WITH_AES_128_GCM_SHA256",
            "TLS_RSA_WITH_AES_256_GCM_SHA384"
        )

        @Volatile
        private var cachedFactory: Tls12SocketFactory? = null

        private fun getOrCreateFactory(): Tls12SocketFactory? {
            cachedFactory?.let { return it }
            return synchronized(this) {
                cachedFactory ?: try {
                    val sc = try {
                        SSLContext.getInstance("TLSv1.2")
                    } catch (_: Throwable) {
                        SSLContext.getInstance("TLS")
                    }
                    sc.init(null, null, null)
                    Tls12SocketFactory(sc.socketFactory).also { cachedFactory = it }
                } catch (_: Throwable) {
                    null
                }
            }
        }

        fun applyIfLegacy(conn: HttpsURLConnection) {
            if (Build.VERSION.SDK_INT in 16..21) {
                getOrCreateFactory()?.let { conn.sslSocketFactory = it }
            }
        }
    }
}
