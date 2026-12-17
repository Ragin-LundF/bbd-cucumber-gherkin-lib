package com.ragin.bdd.cucumber.rest.glue

import com.ragin.bdd.cucumber.config.BddProperties
import com.ragin.bdd.cucumber.core.ScenarioStateContext
import com.ragin.bdd.cucumber.rest.httpclient.BddRestClient
import com.ragin.bdd.cucumber.utils.BddJsonUtils
import com.sun.net.httpserver.HttpServer
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.util.Collections
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The proxy sentence changes JVM-wide state that no scenario reset restores, so it is covered here
 * instead of in a feature file, where it would route every later scenario through the proxy.
 */
internal class WhenRESTExecutionGlueProxyTests {
    private val proxiedRequestUris: MutableList<String> = Collections.synchronizedList(mutableListOf())
    private lateinit var proxy: HttpServer
    private var previousProxyHost: String? = null
    private var previousProxyPort: Int? = null

    @BeforeTest
    fun startProxy() {
        previousProxyHost = ScenarioStateContext.dynamicProxyHost
        previousProxyPort = ScenarioStateContext.dynamicProxyPort
        ScenarioStateContext.reset()
        proxy = HttpServer.create(InetSocketAddress("localhost", 0), 0)
        proxy.createContext("/") { exchange ->
            proxiedRequestUris += exchange.requestURI.toString()
            val response = PROXY_RESPONSE.toByteArray(charset = StandardCharsets.UTF_8)
            exchange.sendResponseHeaders(HttpStatus.OK.value(), response.size.toLong())
            exchange.responseBody.use { it.write(response) }
        }
        proxy.start()
    }

    @AfterTest
    fun stopProxy() {
        proxy.stop(0)
        ScenarioStateContext.dynamicProxyHost = previousProxyHost
        ScenarioStateContext.dynamicProxyPort = previousProxyPort
        ScenarioStateContext.reset()
    }

    @Test
    internal fun `configured proxy receives the request for an unreachable target host`() {
        val glue = createGlue()

        glue.givenProxy(host = "localhost", port = proxy.address.port.toString())
        glue.whenExecutingCallToUri(httpMethod = HttpMethod.GET, uri = UNREACHABLE_TARGET)

        assertEquals(expected = listOf(UNREACHABLE_TARGET), actual = proxiedRequestUris.toList())
        assertEquals(expected = PROXY_RESPONSE, actual = ScenarioStateContext.latestResponse?.body)
    }

    private fun createGlue(): WhenRESTExecutionGlue {
        val properties = BddProperties(
            authorization = null,
            proxy = null,
            server = null,
            ssl = null
        )
        return WhenRESTExecutionGlue(
            jsonUtils = BddJsonUtils(
                jsonMatcher = emptyList(),
                bddCucumberDateTimeFormatter = emptyList(),
                bddProperties = properties
            ),
            bddProperties = properties,
            restClient = BddRestClient(bddProperties = properties)
        )
    }

    private companion object {
        // The .invalid TLD never resolves: only a request sent through the proxy can be answered.
        private const val UNREACHABLE_TARGET = "http://target.invalid/api/proxied"
        private const val PROXY_RESPONSE = """{"proxied":true}"""
    }
}
