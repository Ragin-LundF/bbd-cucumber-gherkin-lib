package com.ragin.bdd.cucumber.rest.httpclient

import com.ragin.bdd.cucumber.config.BddProperties
import com.ragin.bdd.cucumbertests.fake.LocalHttpsServer
import com.ragin.bdd.cucumbertests.fake.LocalHttpsServer.Companion.UNTRUSTED
import com.ragin.bdd.cucumbertests.fake.LocalHttpsServer.Companion.WRONG_HOST
import com.ragin.bdd.cucumbertests.fake.LocalHttpsServer.Companion.clientContextTrusting
import com.ragin.bdd.cucumbertests.fake.RecordingSslContext
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException
import org.springframework.http.HttpMethod
import java.net.ServerSocket
import java.net.URI
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

internal class ClientHttpRequestFactoryTests {
    @Test
    internal fun `a given SSL context opens the TLS connection and the proxy is kept`() {
        val sslContext = RecordingSslContext()

        val proxyRequestLine = httpsCallThroughProxy { proxyPort ->
            ClientHttpRequestFactory(bddProperties = propertiesWithProxy(port = proxyPort), sslContext = sslContext)
        }

        assertEquals(expected = "CONNECT $TARGET_HOST:$TARGET_PORT HTTP/1.1", actual = proxyRequestLine)
        assertTrue(actual = sslContext.socketFactoryUsed)
    }

    @Test
    internal fun `without an SSL context the client still tunnels https through the proxy`() {
        val proxyRequestLine = httpsCallThroughProxy { proxyPort ->
            ClientHttpRequestFactory(bddProperties = propertiesWithProxy(port = proxyPort))
        }

        assertEquals(expected = "CONNECT $TARGET_HOST:$TARGET_PORT HTTP/1.1", actual = proxyRequestLine)
    }

    @Test
    internal fun `with a context, disableHostnameCheck accepts a trusted certificate for another host only`() {
        val factory = factory(
            sslContext = clientContextTrusting(keyStoreName = WRONG_HOST),
            disableHostnameCheck = true,
        )

        assertEquals(expected = NO_CONTENT, actual = statusCode(factory = factory, keyStoreName = WRONG_HOST))
        assertFailsWith<SSLHandshakeException> { statusCode(factory = factory, keyStoreName = UNTRUSTED) }
    }

    @Test
    internal fun `with a context and both checks on, a trusted certificate for another host is rejected`() {
        val factory = factory(sslContext = clientContextTrusting(keyStoreName = WRONG_HOST))

        assertFailsWith<SSLException> { statusCode(factory = factory, keyStoreName = WRONG_HOST) }
    }

    @Test
    internal fun `without a context, disableCheck trusts any certificate but still checks the host name`() {
        val factory = factory(disableCheck = true)

        assertEquals(expected = NO_CONTENT, actual = statusCode(factory = factory, keyStoreName = UNTRUSTED))
        assertFailsWith<SSLException> { statusCode(factory = factory, keyStoreName = WRONG_HOST) }
    }

    @Test
    internal fun `without a context, both flags accept an unknown certificate for another host`() {
        val factory = factory(disableCheck = true, disableHostnameCheck = true)

        assertEquals(expected = NO_CONTENT, actual = statusCode(factory = factory, keyStoreName = WRONG_HOST))
    }

    @Test
    internal fun `with a context, disableCheck never trusts all and the host name is still checked`() {
        val factory = factory(sslContext = clientContextTrusting(keyStoreName = WRONG_HOST), disableCheck = true)

        assertFailsWith<SSLHandshakeException> { statusCode(factory = factory, keyStoreName = UNTRUSTED) }
        assertFailsWith<SSLException> { statusCode(factory = factory, keyStoreName = WRONG_HOST) }
    }

    @Test
    internal fun `without a context, disableHostnameCheck alone keeps the default trust`() {
        val factory = factory(disableHostnameCheck = true)

        assertFailsWith<SSLHandshakeException> { statusCode(factory = factory, keyStoreName = UNTRUSTED) }
    }

    @Test
    internal fun `the global ssl properties reach the factory through the one-argument constructor`() {
        val properties = BddProperties(
            authorization = null,
            proxy = null,
            server = null,
            ssl = BddProperties.SSL(disableCheck = true, disableHostnameCheck = true),
        )

        val factory = ClientHttpRequestFactory(bddProperties = properties)

        assertEquals(expected = NO_CONTENT, actual = statusCode(factory = factory, keyStoreName = WRONG_HOST))
    }

    private fun factory(
        sslContext: SSLContext? = null,
        disableCheck: Boolean = false,
        disableHostnameCheck: Boolean = false,
    ): ClientHttpRequestFactory {
        val properties = BddProperties(authorization = null, proxy = null, server = null, ssl = null)
        return ClientHttpRequestFactory(
            bddProperties = properties,
            sslContext = sslContext,
            disableCheck = disableCheck,
            disableHostnameCheck = disableHostnameCheck,
        )
    }

    private fun statusCode(factory: ClientHttpRequestFactory, keyStoreName: String): Int {
        LocalHttpsServer(keyStoreName = keyStoreName).use { server ->
            factory.createRequestFactory().createRequest(URI(server.url), HttpMethod.GET).execute().use { response ->
                return response.statusCode.value()
            }
        }
    }

    /**
     * Sends an https request through a fake proxy that accepts the tunnel and then closes it.
     * The TLS handshake fails on purpose; only the proxy line and the used socket factory matter.
     */
    private fun httpsCallThroughProxy(factoryFor: (proxyPort: Int) -> ClientHttpRequestFactory): String {
        ServerSocket(0).use { proxy ->
            proxy.soTimeout = TIMEOUT_MILLIS
            val requestLine = CompletableFuture.supplyAsync { acceptTunnel(proxy = proxy) }
            val requestFactory = factoryFor(proxy.localPort).createRequestFactory()

            runCatching {
                requestFactory.createRequest(URI("https://$TARGET_HOST:$TARGET_PORT/"), HttpMethod.GET).execute()
            }

            return requestLine.get(TIMEOUT_MILLIS.toLong(), TimeUnit.MILLISECONDS)
        }
    }

    private fun acceptTunnel(proxy: ServerSocket): String {
        proxy.accept().use { socket ->
            socket.soTimeout = TIMEOUT_MILLIS
            val requestLine = socket.getInputStream().bufferedReader().readLine()
            socket.getOutputStream().write("HTTP/1.1 200 Connection established\r\n\r\n".toByteArray())
            socket.getOutputStream().flush()
            return requestLine
        }
    }

    private fun propertiesWithProxy(port: Int): BddProperties {
        return BddProperties(
            authorization = null,
            proxy = BddProperties.Proxy(host = "localhost", port = port),
            server = null,
            ssl = null,
        )
    }

    private companion object {
        private const val TARGET_HOST = "service.invalid"
        private const val TARGET_PORT = 8443
        private const val TIMEOUT_MILLIS = 5_000
        private const val NO_CONTENT = 204
    }
}
