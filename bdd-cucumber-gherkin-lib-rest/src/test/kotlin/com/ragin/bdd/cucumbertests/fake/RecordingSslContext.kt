package com.ragin.bdd.cucumbertests.fake

import javax.net.ssl.KeyManager
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLContextSpi
import javax.net.ssl.SSLEngine
import javax.net.ssl.SSLServerSocketFactory
import javax.net.ssl.SSLSessionContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManager
import java.security.SecureRandom

/**
 * TLS context backed by the JVM default that records whether a client opened a socket with it.
 */
internal class RecordingSslContext private constructor(private val spi: RecordingSpi) : SSLContext(spi, null, "TLS") {
    constructor() : this(spi = RecordingSpi(delegate = SSLContext.getInstance("TLS")))

    val socketFactoryUsed: Boolean
        get() = spi.socketFactoryUsed

    private class RecordingSpi(private val delegate: SSLContext) : SSLContextSpi() {
        @Volatile
        var socketFactoryUsed = false

        init {
            delegate.init(null, null, null)
        }

        override fun engineGetSocketFactory(): SSLSocketFactory {
            socketFactoryUsed = true
            return delegate.socketFactory
        }

        override fun engineInit(km: Array<out KeyManager>?, tm: Array<out TrustManager>?, sr: SecureRandom?) {
            delegate.init(km, tm, sr)
        }

        override fun engineGetServerSocketFactory(): SSLServerSocketFactory {
            return delegate.serverSocketFactory
        }

        override fun engineCreateSSLEngine(): SSLEngine {
            return delegate.createSSLEngine()
        }

        override fun engineCreateSSLEngine(host: String?, port: Int): SSLEngine {
            return delegate.createSSLEngine(host, port)
        }

        override fun engineGetServerSessionContext(): SSLSessionContext {
            return delegate.serverSessionContext
        }

        override fun engineGetClientSessionContext(): SSLSessionContext {
            return delegate.clientSessionContext
        }
    }
}
