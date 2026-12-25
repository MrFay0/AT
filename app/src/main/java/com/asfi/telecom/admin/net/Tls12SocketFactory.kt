package com.asfi.telecom.admin.net

import android.os.Build
import java.net.InetAddress
import java.net.Socket
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Enables TLSv1.2 and TLSv1.1 on Android 4.1.2 - 4.4.x (API 16-20), where OpenSSL supports
 * TLS 1.2 natively but leaves it disabled by default on SSLSocket instances.
 */
class Tls12SocketFactory(private val delegate: SSLSocketFactory) : SSLSocketFactory() {

    override fun getDefaultCipherSuites(): Array<String> = delegate.defaultCipherSuites
    override fun getSupportedCipherSuites(): Array<String> = delegate.supportedCipherSuites

    override fun createSocket(s: Socket?, host: String?, port: Int, autoClose: Boolean): Socket =
        enableTls(delegate.createSocket(s, host, port, autoClose))

    override fun createSocket(host: String?, port: Int): Socket =
        enableTls(delegate.createSocket(host, port))

    override fun createSocket(host: String?, port: Int, localHost: InetAddress?, localPort: Int): Socket =
        enableTls(delegate.createSocket(host, port, localHost, localPort))

    override fun createSocket(host: InetAddress?, port: Int): Socket =
        enableTls(delegate.createSocket(host, port))

    override fun createSocket(address: InetAddress?, port: Int, localAddress: InetAddress?, localPort: Int): Socket =
        enableTls(delegate.createSocket(address, port, localAddress, localPort))

    private fun enableTls(socket: Socket): Socket {
        if (socket is SSLSocket) {
            val supported = socket.supportedProtocols.toSet()
            val desired = ArrayList<String>()
            if ("TLSv1.2" in supported) desired.add("TLSv1.2")
            if ("TLSv1.1" in supported) desired.add("TLSv1.1")
            if (desired.isEmpty() && "TLSv1" in supported) desired.add("TLSv1")
            if (desired.isNotEmpty()) {
                socket.enabledProtocols = desired.toTypedArray()
            }
        }
        return socket
    }

    companion object {
        @Volatile
        private var cachedFactory: Tls12SocketFactory? = null

        private fun getOrCreateFactory(): Tls12SocketFactory? {
            cachedFactory?.let { return it }
            return synchronized(this) {
                cachedFactory ?: try {
                    val sc = SSLContext.getInstance("TLS")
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
