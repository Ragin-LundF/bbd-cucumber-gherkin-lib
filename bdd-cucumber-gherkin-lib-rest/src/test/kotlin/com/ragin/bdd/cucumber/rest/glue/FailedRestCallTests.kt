package com.ragin.bdd.cucumber.rest.glue

import com.ragin.bdd.cucumber.config.BddProperties
import com.ragin.bdd.cucumber.core.ScenarioStateContext
import com.ragin.bdd.cucumber.rest.httpclient.BddRestClient
import com.ragin.bdd.cucumber.utils.BddJsonUtils
import com.sun.net.httpserver.HttpServer
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import java.io.IOException
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * A call that fails without a response must not leave the response of an earlier call behind,
 * or a following check passes on that stale response.
 */
internal class FailedRestCallTests {
    private val failedPollAttempts = AtomicInteger()
    private val answeredFlakyCalls = AtomicInteger()
    private lateinit var server: HttpServer

    @BeforeTest
    fun startServer() {
        ScenarioStateContext.reset()
        server = HttpServer.create(InetSocketAddress("localhost", 0), 0)
        server.createContext(OK_PATH) { exchange ->
            exchange.sendResponseHeaders(HttpStatus.OK.value(), -1)
            exchange.close()
        }
        // The server drops the connection without an answer, so the client call fails.
        server.createContext(BROKEN_PATH) { throw IOException("connection dropped by test server") }
        // Drops every call until a whole poll attempt has failed, including the HTTP client's own retries.
        server.createContext(FLAKY_PATH) { exchange ->
            if (failedPollAttempts.get() == 0) {
                throw IOException("connection dropped by test server")
            }
            answeredFlakyCalls.incrementAndGet()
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
    internal fun `a call that fails without a response clears the response of the previous call`() {
        val glue = createWhenGlue()
        glue.whenExecutingCallToUri(httpMethod = HttpMethod.GET, uri = OK_PATH)

        glue.whenExecutingCallToUri(httpMethod = HttpMethod.GET, uri = BROKEN_PATH)

        assertNull(actual = ScenarioStateContext.latestResponse)
    }

    @Test
    internal fun `a response check without a stored response fails with a clear message`() {
        val glue = createThenGlue()

        val error = assertFailsWith<AssertionError> {
            glue.thenEnsureTheResponseCodeAndBodyIsEqualTo(expectedStatusCode = 200, expectedBody = "{}")
        }

        assertTrue(
            actual = error.message.orEmpty().contains(other = "No response received"),
            message = "Message was ${error.message}"
        )
    }

    @Test
    internal fun `poll request does not pass on the response of an earlier call when every attempt fails`() {
        val glue = createWhenGlue()
        glue.whenExecutingCallToUri(httpMethod = HttpMethod.GET, uri = OK_PATH)
        ScenarioStateContext.polling.numberOfPolls = 2
        ScenarioStateContext.uriPath = BROKEN_PATH

        val error = assertFailsWith<AssertionError> {
            glue.whenExecutingPollingUntilResponseCodeIsEqual(httpMethod = HttpMethod.GET, expectedStatusCode = 200)
        }

        assertTrue(
            actual = error.message.orEmpty().contains(other = "No response received"),
            message = "Message was ${error.message}"
        )
    }

    @Test
    internal fun `poll request keeps polling after an attempt without response`() {
        val properties = bddProperties()
        val glue = object : WhenRESTExecutionGlue(
            jsonUtils = jsonUtils(properties = properties),
            bddProperties = properties,
            restClient = BddRestClient(bddProperties = properties)
        ) {
            // called once per attempt that failed without a response, after the client's own retries
            override fun handleRestError(error: Throwable) {
                failedPollAttempts.incrementAndGet()
                super.handleRestError(error = error)
            }
        }
        ScenarioStateContext.polling.numberOfPolls = 3
        ScenarioStateContext.uriPath = FLAKY_PATH

        glue.whenExecutingPollingUntilResponseCodeIsEqual(httpMethod = HttpMethod.GET, expectedStatusCode = 200)

        assertEquals(expected = 1, actual = failedPollAttempts.get())
        assertEquals(expected = 1, actual = answeredFlakyCalls.get(), message = "polling must stop on the first match")
        assertEquals(expected = HttpStatus.OK, actual = ScenarioStateContext.latestResponse?.statusCode)
    }

    private fun createWhenGlue(): WhenRESTExecutionGlue {
        val properties = bddProperties()
        return WhenRESTExecutionGlue(
            jsonUtils = jsonUtils(properties = properties),
            bddProperties = properties,
            restClient = BddRestClient(bddProperties = properties)
        )
    }

    private fun createThenGlue(): ThenRESTValidationGlue {
        val properties = bddProperties()
        return ThenRESTValidationGlue(jsonUtils = jsonUtils(properties = properties), bddProperties = properties)
    }

    private fun jsonUtils(properties: BddProperties): BddJsonUtils {
        return BddJsonUtils(
            jsonMatcher = emptyList(),
            bddCucumberDateTimeFormatter = emptyList(),
            bddProperties = properties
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
        private const val BROKEN_PATH = "/broken"
        private const val FLAKY_PATH = "/flaky"
    }
}
