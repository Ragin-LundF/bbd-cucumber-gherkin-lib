package com.ragin.bdd.cucumber.rest.executor

import com.ragin.bdd.cucumber.config.BddProperties
import com.ragin.bdd.cucumber.core.ScenarioStateContext
import com.ragin.bdd.cucumber.rest.httpclient.BddRestClient
import com.ragin.bdd.cucumber.utils.BddJsonUtils
import com.ragin.bdd.cucumbertests.extension.NamedHeaderRestClient
import com.ragin.bdd.cucumbertests.extension.OwnTargetUrlHooks
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import org.springframework.core.env.StandardEnvironment
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

internal class RestExecutorTests {
    private lateinit var server: HttpServer
    private val pollCalls = AtomicInteger()

    @BeforeTest
    fun startServer() {
        ScenarioStateContext.reset()
        server = HttpServer.create(InetSocketAddress("localhost", 0), 0)
        server.createContext(ITEM_PATH) { exchange ->
            respond(exchange = exchange, status = HttpStatus.CREATED, body = ITEM_BODY)
        }
        server.createContext(POLL_PATH) { exchange ->
            if (pollCalls.incrementAndGet() < READY_AFTER_CALLS) {
                respond(exchange = exchange, status = HttpStatus.ACCEPTED, body = "{}")
            } else {
                respond(exchange = exchange, status = HttpStatus.OK, body = ITEM_BODY)
            }
        }
        server.createContext(PARTNER_PATH, ::echoClient)
        server.createContext(OTHER_PATH, ::echoClient)
        server.start()
    }

    @AfterTest
    fun stopServer() {
        server.stop(0)
        ScenarioStateContext.reset()
    }

    @Test
    internal fun `execute without a glue class stores the response of the server`() {
        ScenarioStateContext.uriPath = ITEM_PATH

        restExecutor().execute(httpMethod = HttpMethod.GET, authorized = false)

        val response = ScenarioStateContext.latestResponse
        assertEquals(expected = HttpStatus.CREATED.value(), actual = response?.statusCode?.value())
        assertEquals(expected = ITEM_BODY, actual = response?.body)
    }

    @Test
    internal fun `poll without a glue class repeats the request until status and body match`() {
        ScenarioStateContext.uriPath = POLL_PATH
        ScenarioStateContext.polling.numberOfPolls = 5
        ScenarioStateContext.polling.pollEverySeconds = 0

        restExecutor().poll(
            httpMethod = HttpMethod.GET,
            authorized = false,
            expectedStatusCode = HttpStatus.OK.value(),
            expectedBody = ITEM_BODY
        )

        assertEquals(expected = READY_AFTER_CALLS, actual = pollCalls.get())
    }

    @Test
    internal fun `configureClient keeps the client while the proxy is unchanged`() {
        val restClient = BddRestClient(bddProperties = bddProperties())
        val clientBefore = restClient.client

        restExecutor(restClient = restClient).configureClient()

        assertSame(expected = clientBefore, actual = restClient.client)
    }

    @Test
    internal fun `a targetUrlFor override after a request to a service that names a client uses the default client`() {
        val restClient = NamedHeaderRestClient(bddProperties = partnerServiceProperties())
        lateinit var executor: RestExecutor
        val hooks = OwnTargetUrlHooks(executor = { executor }, ownPath = OTHER_PATH, ownUrl = urlOf(path = OTHER_PATH))
        executor = restExecutor(restClient = restClient, bddProperties = partnerServiceProperties(), hooks = hooks)

        ScenarioStateContext.uriPath = PARTNER_PATH
        executor.execute(httpMethod = HttpMethod.GET, authorized = false)
        val partnerBody = ScenarioStateContext.latestResponse?.body
        ScenarioStateContext.uriPath = OTHER_PATH
        executor.execute(httpMethod = HttpMethod.GET, authorized = false)

        assertEquals(expected = "partner", actual = partnerBody)
        assertEquals(expected = DEFAULT_CLIENT_HEADER, actual = ScenarioStateContext.latestResponse?.body)
    }

    @Test
    internal fun `the client read directly after a request to a service that names a client is the default client`() {
        val restClient = NamedHeaderRestClient(bddProperties = partnerServiceProperties())
        ScenarioStateContext.uriPath = PARTNER_PATH

        restExecutor(restClient = restClient, bddProperties = partnerServiceProperties())
            .execute(httpMethod = HttpMethod.GET, authorized = false)

        assertEquals(expected = "partner", actual = ScenarioStateContext.latestResponse?.body)
        assertEquals(
            expected = DEFAULT_CLIENT_HEADER,
            actual = restClient.client.get().uri(urlOf(path = OTHER_PATH)).retrieve().body(String::class.java)
        )
    }

    private fun partnerServiceProperties(): BddProperties {
        return bddProperties().copy(
            clients = mapOf("partner" to BddProperties.Client()),
            services = mapOf(
                "partner-api" to BddProperties.Service(
                    host = "localhost",
                    port = server.address.port.toString(),
                    pathPrefixes = listOf(PARTNER_PATH),
                    client = "partner"
                )
            )
        )
    }

    private fun urlOf(path: String): String {
        return "http://localhost:${server.address.port}$path"
    }

    private fun echoClient(exchange: HttpExchange) {
        val clientHeader = exchange.requestHeaders[NamedHeaderRestClient.CUSTOMIZED_BY_HEADER].orEmpty()
        respond(exchange = exchange, status = HttpStatus.OK, body = clientHeader.joinToString(separator = ","))
    }

    private fun bddProperties(): BddProperties {
        return BddProperties(
            authorization = null,
            proxy = null,
            server = BddProperties.Server(protocol = "http", host = "localhost", port = server.address.port.toString()),
            ssl = null
        )
    }

    private fun restExecutor(
        restClient: BddRestClient = BddRestClient(bddProperties = bddProperties()),
        bddProperties: BddProperties = bddProperties(),
        hooks: RestExecutorHooks? = null
    ): RestExecutor {
        return RestExecutor(
            restClient = restClient,
            bddProperties = bddProperties,
            jsonUtils = BddJsonUtils(
                jsonMatcher = emptyList(),
                bddCucumberDateTimeFormatter = emptyList(),
                bddProperties = bddProperties
            ),
            environment = { StandardEnvironment() },
            hooks = hooks
        )
    }

    private fun respond(exchange: HttpExchange, status: HttpStatus, body: String) {
        val bytes = body.toByteArray()
        exchange.responseHeaders.add("Content-Type", "application/json")
        exchange.sendResponseHeaders(status.value(), bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    private companion object {
        private const val PARTNER_PATH = "/partner/client"
        private const val OTHER_PATH = "/client"
        private const val DEFAULT_CLIENT_HEADER = "default-only,default"
        private const val ITEM_PATH = "/items"
        private const val POLL_PATH = "/poll"
        private const val ITEM_BODY = """{"id":1}"""
        private const val READY_AFTER_CALLS = 2
    }
}
