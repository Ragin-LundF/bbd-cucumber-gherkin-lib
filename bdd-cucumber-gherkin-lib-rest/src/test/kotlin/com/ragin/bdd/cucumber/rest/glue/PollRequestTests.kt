package com.ragin.bdd.cucumber.rest.glue

import com.ragin.bdd.cucumber.config.BddProperties
import com.ragin.bdd.cucumber.core.ScenarioStateContext
import com.ragin.bdd.cucumber.rest.httpclient.BddRestClient
import com.ragin.bdd.cucumber.utils.BddJsonUtils
import com.sun.net.httpserver.HttpServer
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import java.net.InetSocketAddress
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

internal class PollRequestTests {
    private lateinit var server: HttpServer

    @BeforeTest
    fun startServer() {
        ScenarioStateContext.reset()
        server = HttpServer.create(InetSocketAddress("localhost", 0), 0)
        server.createContext(OK_PATH) { exchange ->
            exchange.sendResponseHeaders(HttpStatus.OK.value(), -1)
            exchange.close()
        }
        server.start()
    }

    @AfterTest
    fun stopServer() {
        server.stop(0)
        ScenarioStateContext.reset()
    }

    @Test
    internal fun `poll request that never matches does not wait after the last attempt`() {
        val glue = WhenRESTExecutionGlue(
            jsonUtils = BddJsonUtils(
                jsonMatcher = emptyList(),
                bddCucumberDateTimeFormatter = emptyList(),
                bddProperties = bddProperties()
            ),
            bddProperties = bddProperties(),
            restClient = BddRestClient(bddProperties = bddProperties())
        )
        ScenarioStateContext.polling.numberOfPolls = 1
        ScenarioStateContext.polling.pollEverySeconds = 5
        ScenarioStateContext.uriPath = OK_PATH
        val startedAt = System.nanoTime()

        val error = assertFailsWith<AssertionError> {
            glue.whenExecutingPollingUntilResponseCodeIsEqual(httpMethod = HttpMethod.GET, expectedStatusCode = 201)
        }

        val elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt)
        assertTrue(actual = elapsedMillis < MAXIMUM_SINGLE_ATTEMPT_MILLIS, message = "Polling took $elapsedMillis ms")
        assertTrue(
            actual = error.message.orEmpty().startsWith(prefix = "Expected status code 201 but was 200"),
            message = "Message was ${error.message}"
        )
    }

    private fun bddProperties(): BddProperties {
        return BddProperties(
            authorization = null,
            proxy = null,
            server = BddProperties.Server(
                protocol = "http",
                host = "localhost",
                port = server.address.port.toString()
            ),
            ssl = null
        )
    }

    private companion object {
        private const val OK_PATH = "/ok"

        // The old loop slept a full interval (5 s) after the only attempt; one local call stays well below,
        // even in a cold JVM. Only the old code pays the interval, a green run takes milliseconds.
        private const val MAXIMUM_SINGLE_ATTEMPT_MILLIS = 4_000L
    }
}
