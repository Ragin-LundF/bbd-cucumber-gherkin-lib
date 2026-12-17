package com.ragin.bdd.cucumber.rest.glue

import com.ragin.bdd.cucumber.config.BddProperties
import com.ragin.bdd.cucumber.core.ScenarioStateContext
import com.ragin.bdd.cucumber.rest.httpclient.BddRestClient
import com.ragin.bdd.cucumber.utils.BddJsonUtils
import com.ragin.bdd.cucumbertests.extension.DispatchRecordingRestGlue
import com.sun.net.httpserver.HttpServer
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.web.client.HttpServerErrorException
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Proves that the request and poll flows of [BaseRESTExecutionGlue] call back the consumer's overrides.
 */
internal class BaseRESTExecutionGlueDispatchTests {
    private lateinit var server: HttpServer
    private val pollCalls = AtomicInteger()

    @BeforeTest
    fun startServer() {
        ScenarioStateContext.reset()
        server = HttpServer.create(InetSocketAddress("localhost", 0), 0)
        server.createContext(POLL_PATH) { exchange ->
            val ready = pollCalls.incrementAndGet() > 1
            val bytes = (if (ready) ITEM_BODY else "{}").toByteArray()
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(HttpStatus.OK.value(), bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
    }

    @AfterTest
    fun stopServer() {
        server.stop(0)
        ScenarioStateContext.reset()
    }

    @Test
    internal fun `poll with a body sends each attempt and checks each body through the overrides`() {
        val glue = createGlue()
        ScenarioStateContext.uriPath = POLL_PATH
        ScenarioStateContext.polling.numberOfPolls = 3
        ScenarioStateContext.polling.pollEverySeconds = 0

        glue.pollUntilOk(expectedBody = ITEM_BODY)

        val attempt = listOf("executeRequest", "exchange", "setLatestResponse", "assertJSONisEqual")
        assertEquals(expected = attempt + attempt, actual = glue.calledOverrides)
    }

    @Test
    internal fun `server error thrown by the exchange override is stored through the setLatestResponse override`() {
        val failure = HttpServerErrorException.create(
            HttpStatus.SERVICE_UNAVAILABLE,
            "Service Unavailable",
            HttpHeaders.EMPTY,
            ERROR_BODY.toByteArray(),
            StandardCharsets.UTF_8
        )
        val glue = createGlue(exchangeFailure = failure)
        ScenarioStateContext.uriPath = POLL_PATH

        glue.send()

        assertEquals(
            expected = listOf("executeRequest", "exchange", "setLatestResponse"),
            actual = glue.calledOverrides
        )
        val response = ScenarioStateContext.latestResponse
        assertEquals(expected = HttpStatus.SERVICE_UNAVAILABLE.value(), actual = response?.statusCode?.value())
        assertEquals(expected = ERROR_BODY, actual = response?.body)
    }

    private fun createGlue(exchangeFailure: Throwable? = null): DispatchRecordingRestGlue {
        val bddProperties = BddProperties(
            authorization = null,
            proxy = null,
            server = BddProperties.Server(protocol = "http", host = "localhost", port = server.address.port.toString()),
            ssl = null
        )
        return DispatchRecordingRestGlue(
            jsonUtils = BddJsonUtils(
                jsonMatcher = emptyList(),
                bddCucumberDateTimeFormatter = emptyList(),
                bddProperties = bddProperties
            ),
            bddProperties = bddProperties,
            restClient = BddRestClient(bddProperties = bddProperties),
            exchangeFailure = exchangeFailure
        )
    }

    private companion object {
        private const val POLL_PATH = "/poll"
        private const val ITEM_BODY = """{"id":1}"""
        private const val ERROR_BODY = """{"error":"down"}"""
    }
}
