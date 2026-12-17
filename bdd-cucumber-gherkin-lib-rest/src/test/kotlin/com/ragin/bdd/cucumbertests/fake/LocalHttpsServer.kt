package com.ragin.bdd.cucumbertests.fake

import com.sun.net.httpserver.HttpsConfigurator
import com.sun.net.httpserver.HttpsServer
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import java.net.InetAddress
import java.net.InetSocketAddress
import java.security.KeyStore

/**
 * One-way TLS server on a loopback ephemeral port that answers every request with 204.
 *
 * The keystores under `src/test/resources/tls` are self-signed and were made with:
 * ```
 * keytool -genkeypair -alias server -keyalg EC -groupname secp256r1 -validity 36500 \
 *   -dname "CN=wrong-host.invalid" -ext "SAN=dns:wrong-host.invalid" \
 *   -keystore wrong-host.p12 -storetype PKCS12 -storepass changeit
 * keytool -genkeypair -alias server -keyalg EC -groupname secp256r1 -validity 36500 \
 *   -dname "CN=localhost" -ext "SAN=dns:localhost,ip:127.0.0.1" \
 *   -keystore untrusted.p12 -storetype PKCS12 -storepass changeit
 * ```
 */
internal class LocalHttpsServer(keyStoreName: String) : AutoCloseable {
    private val server = HttpsServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
        httpsConfigurator = HttpsConfigurator(serverContext(keyStore = loadKeyStore(name = keyStoreName)))
        createContext("/") { exchange ->
            exchange.sendResponseHeaders(NO_CONTENT, -1)
            exchange.close()
        }
        start()
    }

    val url: String = "https://${server.address.address.hostAddress}:${server.address.port}/"

    override fun close() {
        server.stop(0)
    }

    companion object {
        const val WRONG_HOST = "tls/wrong-host.p12"
        const val UNTRUSTED = "tls/untrusted.p12"
        private const val NO_CONTENT = 204
        private val PASSWORD = "changeit".toCharArray()

        /** Client context that trusts only the certificate of the given keystore. */
        fun clientContextTrusting(keyStoreName: String): SSLContext {
            val trustStore = trustStoreWith(keyStoreName = keyStoreName)
            val trustManagers = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
                .apply { init(trustStore) }
                .trustManagers
            return SSLContext.getInstance("TLS").apply { init(null, trustManagers, null) }
        }

        /** Trust store that holds only the certificate of the given keystore. */
        fun trustStoreWith(keyStoreName: String): KeyStore {
            return KeyStore.getInstance("PKCS12").apply {
                load(null, null)
                setCertificateEntry("server", loadKeyStore(name = keyStoreName).getCertificate("server"))
            }
        }

        private fun serverContext(keyStore: KeyStore): SSLContext {
            val keyManagers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
                .apply { init(keyStore, PASSWORD) }
                .keyManagers
            return SSLContext.getInstance("TLS").apply { init(keyManagers, null, null) }
        }

        private fun loadKeyStore(name: String): KeyStore {
            val stream = requireNotNull(LocalHttpsServer::class.java.classLoader.getResourceAsStream(name)) {
                "Missing test keystore $name"
            }
            return stream.use { KeyStore.getInstance("PKCS12").apply { load(it, PASSWORD) } }
        }
    }
}
