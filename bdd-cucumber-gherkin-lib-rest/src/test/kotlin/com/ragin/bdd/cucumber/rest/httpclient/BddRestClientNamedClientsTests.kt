package com.ragin.bdd.cucumber.rest.httpclient

import com.ragin.bdd.cucumber.config.BddProperties
import com.ragin.bdd.cucumber.core.ScenarioStateContext
import com.ragin.bdd.cucumbertests.extension.NamedHeaderRestClient
import com.ragin.bdd.cucumbertests.fake.LocalHttpsServer
import com.sun.net.httpserver.HttpServer
import org.springframework.boot.ssl.DefaultSslBundleRegistry
import org.springframework.boot.ssl.SslBundle
import org.springframework.boot.ssl.SslStoreBundle
import org.springframework.context.support.StaticApplicationContext
import org.springframework.web.client.ResourceAccessException
import org.springframework.web.client.RestClient
import java.net.InetSocketAddress
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotSame
import kotlin.test.assertSame

internal class BddRestClientNamedClientsTests {
    private val withPartner = propertiesWith(clients = mapOf("partner" to BddProperties.Client()))
    private val withPartnerBundle = propertiesWith(
        clients = mapOf("partner" to BddProperties.Client(sslBundle = "partner-tls"))
    )
    private var previousProxyHost: String? = null
    private var previousProxyPort: Int? = null

    @BeforeTest
    fun rememberState() {
        previousProxyHost = ScenarioStateContext.dynamicProxyHost
        previousProxyPort = ScenarioStateContext.dynamicProxyPort
    }

    @AfterTest
    fun restoreState() {
        ScenarioStateContext.dynamicProxyHost = previousProxyHost
        ScenarioStateContext.dynamicProxyPort = previousProxyPort
        ScenarioStateContext.clientName = null
    }

    @Test
    internal fun `the default client is the same instance on every call`() {
        val restClient = BddRestClient(bddProperties = withPartner)

        assertSame(expected = restClient.client, actual = restClient.client)
    }

    @Test
    internal fun `a proxy change rebuilds every built client and no change keeps them`() {
        val restClient = BddRestClient(bddProperties = withPartner)
        val defaultClient = restClient.client
        val partnerClient = clientNamed(restClient = restClient, name = "partner")

        restClient.rebuild()
        val keptDefault = restClient.client
        val keptPartner = clientNamed(restClient = restClient, name = "partner")
        ScenarioStateContext.dynamicProxyHost = "localhost"
        ScenarioStateContext.dynamicProxyPort = PROXY_PORT
        restClient.rebuild()

        assertSame(expected = defaultClient, actual = keptDefault)
        assertSame(expected = partnerClient, actual = keptPartner)
        assertNotSame(illegal = defaultClient, actual = restClient.client)
        assertNotSame(illegal = partnerClient, actual = clientNamed(restClient = restClient, name = "partner"))
    }

    @Test
    internal fun `customize by name configures each client and customize without name only the default`() {
        val received = mutableListOf<List<String>?>()
        val server = HttpServer.create(InetSocketAddress("localhost", 0), 0)
        server.createContext("/") { exchange ->
            received += exchange.requestHeaders[NamedHeaderRestClient.CUSTOMIZED_BY_HEADER]
            exchange.sendResponseHeaders(NO_CONTENT, -1)
            exchange.close()
        }
        server.start()
        try {
            val url = "http://localhost:${server.address.port}/"
            val restClient = NamedHeaderRestClient(bddProperties = withPartner)

            restClient.client.get().uri(url).retrieve().toBodilessEntity()
            clientNamed(restClient = restClient, name = "partner").get().uri(url).retrieve().toBodilessEntity()

            assertEquals(
                expected = listOf(listOf("default-only", "default"), listOf("partner")),
                actual = received.toList()
            )
        } finally {
            server.stop(0)
        }
    }

    @Test
    internal fun `an unknown client name fails with the known names`() {
        val restClient = BddRestClient(
            bddProperties = propertiesWith(
                clients = mapOf("partner" to BddProperties.Client(), "audit" to BddProperties.Client())
            )
        )
        ScenarioStateContext.clientName = "missing"

        val error = assertFailsWith<IllegalArgumentException> { restClient.client }

        assertEquals(
            expected = "Unknown REST client 'missing'. Known clients: audit, default, partner",
            actual = error.message
        )
    }

    @Test
    internal fun `an unknown default client fails with the known names`() {
        val restClient = BddRestClient(
            bddProperties = withPartner.copy(defaultClient = "missing")
        )

        val error = assertFailsWith<IllegalArgumentException> { restClient.client }

        assertEquals(
            expected = "Unknown REST client 'missing'. Known clients: default, partner",
            actual = error.message
        )
    }

    @Test
    internal fun `a client with an SSL bundle uses its trust material`() {
        contextWithBundle(name = "partner-tls", keyStoreName = LocalHttpsServer.UNTRUSTED).use { context ->
            val restClient = BddRestClient(bddProperties = withPartnerBundle, applicationContext = context)

            LocalHttpsServer(keyStoreName = LocalHttpsServer.UNTRUSTED).use { server ->
                assertFailsWith<ResourceAccessException> { request(client = restClient.client, url = server.url) }
                val status = request(client = clientNamed(restClient = restClient, name = "partner"), url = server.url)

                assertEquals(expected = NO_CONTENT, actual = status)
            }
        }
    }

    @Test
    internal fun `a client without disableCheck inherits the global one and its own false wins`() {
        val restClient = BddRestClient(
            bddProperties = propertiesWith(
                ssl = BddProperties.SSL(disableCheck = true, disableHostnameCheck = false),
                clients = mapOf(
                    "inherits" to BddProperties.Client(),
                    "strict" to BddProperties.Client(disableCheck = false)
                )
            )
        )

        LocalHttpsServer(keyStoreName = LocalHttpsServer.UNTRUSTED).use { server ->
            val status = request(client = clientNamed(restClient = restClient, name = "inherits"), url = server.url)

            assertEquals(expected = NO_CONTENT, actual = status)
            assertFailsWith<ResourceAccessException> {
                request(client = clientNamed(restClient = restClient, name = "strict"), url = server.url)
            }
        }
    }

    @Test
    internal fun `a client without disableHostnameCheck inherits the global one and its own false wins`() {
        contextWithBundle(name = "wrong-host-tls", keyStoreName = LocalHttpsServer.WRONG_HOST).use { context ->
            val restClient = BddRestClient(
                bddProperties = propertiesWith(
                    ssl = BddProperties.SSL(disableCheck = false, disableHostnameCheck = true),
                    clients = mapOf(
                        "inherits" to BddProperties.Client(sslBundle = "wrong-host-tls"),
                        "strict" to BddProperties.Client(sslBundle = "wrong-host-tls", disableHostnameCheck = false)
                    )
                ),
                applicationContext = context
            )

            LocalHttpsServer(keyStoreName = LocalHttpsServer.WRONG_HOST).use { server ->
                val status = request(client = clientNamed(restClient = restClient, name = "inherits"), url = server.url)

                assertEquals(expected = NO_CONTENT, actual = status)
                assertFailsWith<ResourceAccessException> {
                    request(client = clientNamed(restClient = restClient, name = "strict"), url = server.url)
                }
            }
        }
    }

    @Test
    internal fun `a client with an SSL bundle but without SslBundles fails on first use`() {
        val restClient = BddRestClient(
            bddProperties = withPartnerBundle
        )

        val error = assertFailsWith<IllegalStateException> { clientNamed(restClient = restClient, name = "partner") }

        assertEquals(
            expected = "REST client 'partner' uses the SSL bundle 'partner-tls', but no SslBundles bean is " +
                "available. Define the bundle under spring.ssl.bundle.*.",
            actual = error.message
        )
    }

    private fun clientNamed(restClient: BddRestClient, name: String): RestClient {
        ScenarioStateContext.clientName = name
        try {
            return restClient.client
        } finally {
            ScenarioStateContext.clientName = null
        }
    }

    private fun request(client: RestClient, url: String): Int {
        return client.get().uri(url).retrieve().toBodilessEntity().statusCode.value()
    }

    private fun contextWithBundle(name: String, keyStoreName: String): StaticApplicationContext {
        val trustStore = LocalHttpsServer.trustStoreWith(keyStoreName = keyStoreName)
        val bundle = SslBundle.of(SslStoreBundle.of(null, null, trustStore))
        return StaticApplicationContext().apply {
            beanFactory.registerSingleton("sslBundles", DefaultSslBundleRegistry(name, bundle))
            refresh()
        }
    }

    private fun propertiesWith(
        clients: Map<String, BddProperties.Client>,
        ssl: BddProperties.SSL? = null
    ): BddProperties {
        return BddProperties(
            authorization = null,
            proxy = null,
            server = null,
            ssl = ssl,
            clients = clients
        )
    }

    private companion object {
        private const val NO_CONTENT = 204
        private const val PROXY_PORT = 3128
    }
}
