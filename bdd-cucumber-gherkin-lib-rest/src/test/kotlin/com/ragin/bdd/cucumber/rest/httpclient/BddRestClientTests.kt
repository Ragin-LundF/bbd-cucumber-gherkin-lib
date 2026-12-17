package com.ragin.bdd.cucumber.rest.httpclient

import com.ragin.bdd.cucumber.config.BddProperties
import com.ragin.bdd.cucumber.core.ScenarioStateContext
import com.ragin.bdd.cucumbertests.extension.HeaderRestClient
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame

internal class BddRestClientTests {
    private val properties = BddProperties(authorization = null, proxy = null, server = null, ssl = null)
    private var previousProxyHost: String? = null
    private var previousProxyPort: Int? = null

    @BeforeTest
    fun rememberProxy() {
        previousProxyHost = ScenarioStateContext.dynamicProxyHost
        previousProxyPort = ScenarioStateContext.dynamicProxyPort
    }

    @AfterTest
    fun restoreProxy() {
        ScenarioStateContext.dynamicProxyHost = previousProxyHost
        ScenarioStateContext.dynamicProxyPort = previousProxyPort
    }

    @Test
    internal fun `rebuild keeps the client while the proxy is unchanged`() {
        val restClient = BddRestClient(bddProperties = properties)
        val firstClient = restClient.client

        restClient.rebuild()

        assertSame(expected = firstClient, actual = restClient.client)
    }

    @Test
    internal fun `rebuild creates a new client after the proxy changed`() {
        val restClient = BddRestClient(bddProperties = properties)
        val clientWithoutProxy = restClient.client

        ScenarioStateContext.dynamicProxyHost = "localhost"
        ScenarioStateContext.dynamicProxyPort = PROXY_PORT
        restClient.rebuild()
        val clientWithProxy = restClient.client
        restClient.rebuild()

        assertNotSame(illegal = clientWithoutProxy, actual = clientWithProxy)
        assertSame(expected = clientWithProxy, actual = restClient.client)
    }

    @Test
    internal fun `customize of a subclass configures the default client also after a proxy change`() {
        val receivedHeaders = mutableListOf<String?>()
        val server = HttpServer.create(InetSocketAddress("localhost", 0), 0)
        server.createContext("/") { exchange ->
            receivedHeaders += exchange.requestHeaders.getFirst(HeaderRestClient.HEADER_NAME)
            exchange.sendResponseHeaders(NO_CONTENT, -1)
            exchange.close()
        }
        server.start()
        try {
            val restClient = HeaderRestClient(bddProperties = properties, headerValue = "own-setup")

            restClient.client.get().uri("http://localhost:${server.address.port}/").retrieve().toBodilessEntity()
            // The server doubles as proxy: the unresolvable host is only answered by the rebuilt client.
            ScenarioStateContext.dynamicProxyHost = "localhost"
            ScenarioStateContext.dynamicProxyPort = server.address.port
            restClient.rebuild()
            restClient.client.get().uri("http://target.invalid/").retrieve().toBodilessEntity()

            assertEquals(expected = listOf<String?>("own-setup", "own-setup"), actual = receivedHeaders.toList())
        } finally {
            server.stop(0)
        }
    }

    private companion object {
        private const val NO_CONTENT = 204
        private const val PROXY_PORT = 3128
    }
}
