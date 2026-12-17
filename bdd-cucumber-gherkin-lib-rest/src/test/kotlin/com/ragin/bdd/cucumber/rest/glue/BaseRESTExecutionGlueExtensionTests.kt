package com.ragin.bdd.cucumber.rest.glue

import com.ragin.bdd.cucumber.config.BddProperties
import com.ragin.bdd.cucumber.core.ScenarioStateContext
import com.ragin.bdd.cucumber.rest.httpclient.BddRestClient
import com.ragin.bdd.cucumber.utils.BddJsonUtils
import com.ragin.bdd.cucumbertests.extension.ExtensionRestGlue
import com.sun.net.httpserver.HttpServer
import io.cucumber.datatable.DataTable
import io.cucumber.datatable.DataTableTypeRegistry
import io.cucumber.datatable.DataTableTypeRegistryTableConverter
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import java.io.IOException
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.util.Collections
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Safety net for consumer glue built on [BaseRESTExecutionGlue]: drives [ExtensionRestGlue] with the
 * real collaborators against a local HTTP server, without Spring or Cucumber.
 */
internal class BaseRESTExecutionGlueExtensionTests {
    private val receivedRequests: MutableList<Map<String, String?>> = Collections.synchronizedList(mutableListOf())
    private lateinit var server: HttpServer

    @BeforeTest
    fun startServer() {
        clearScenarioState()
        server = HttpServer.create(InetSocketAddress("localhost", 0), 0)
        server.createContext("/") { exchange ->
            receivedRequests += mapOf(
                "method" to exchange.requestMethod,
                "path" to exchange.requestURI.path,
                "authorization" to exchange.requestHeaders.getFirst(HttpHeaders.AUTHORIZATION),
                "custom" to exchange.requestHeaders.getFirst(CUSTOM_HEADER),
                "contentType" to exchange.requestHeaders.getFirst(HttpHeaders.CONTENT_TYPE),
                "body" to exchange.requestBody.readBytes().toString(charset = StandardCharsets.UTF_8)
            )
            val response = RESPONSE_BODY.toByteArray(charset = StandardCharsets.UTF_8)
            exchange.sendResponseHeaders(HttpStatus.CREATED.value(), response.size.toLong())
            exchange.responseBody.use { it.write(response) }
        }
        // The server drops the connection without an answer, so the client call fails.
        server.createContext(BROKEN_PATH) { throw IOException("connection dropped by test server") }
        server.start()
    }

    @AfterTest
    fun stopServer() {
        server.stop(0)
        clearScenarioState()
    }

    @Test
    internal fun `short executeRequest passes through every override and stores the response`() {
        val glue = createGlue()
        ScenarioStateContext.uriPath = "/api/\${resource}"

        glue.send(httpMethod = HttpMethod.GET, authorized = false)

        assertEquals(expected = listOf(DATA_TABLE_REQUEST) + SUCCESS_CALLS, actual = glue.calledOverrides)
        val request = receivedRequests.single()
        assertEquals(expected = "GET", actual = request["method"])
        assertEquals(expected = "/api/items", actual = request["path"])
        assertNull(actual = request["authorization"])
        assertStoredResponse()
    }

    @Test
    internal fun `data table executeRequest passes through every override and sends body and bearer token`() {
        val glue = createGlue()
        ScenarioStateContext.uriPath = "/api/\${resource}/{id}"
        ScenarioStateContext.editableBody = """{"name":"Alpha"}"""

        glue.send(
            dataTable = dataTableOf(listOf("URI Elements", "URI Values"), listOf("id", "42")),
            httpMethod = HttpMethod.POST,
            authorized = true
        )

        assertEquals(expected = listOf(DATA_TABLE_REQUEST) + SUCCESS_CALLS, actual = glue.calledOverrides)
        val request = receivedRequests.single()
        assertEquals(expected = "POST", actual = request["method"])
        assertEquals(expected = "/api/items/42", actual = request["path"])
        assertEquals(expected = "Bearer $DEFAULT_TOKEN", actual = request["authorization"])
        assertEquals(expected = """{"name":"Alpha"}""", actual = request["body"])
        assertStoredResponse()
    }

    @Test
    internal fun `short executeRequest hands a failed call to the handleRestError override`() {
        val glue = createGlue()
        ScenarioStateContext.uriPath = BROKEN_PATH

        glue.send(httpMethod = HttpMethod.GET, authorized = false)

        assertEquals(expected = listOf(DATA_TABLE_REQUEST) + FAILURE_CALLS, actual = glue.calledOverrides)
        assertNull(actual = ScenarioStateContext.latestResponse)
    }

    @Test
    internal fun `data table executeRequest hands a failed call to the handleRestError override`() {
        val glue = createGlue()
        ScenarioStateContext.uriPath = "$BROKEN_PATH/{id}"

        glue.send(
            dataTable = dataTableOf(listOf("URI Elements", "URI Values"), listOf("id", "42")),
            httpMethod = HttpMethod.GET,
            authorized = false
        )

        assertEquals(expected = listOf(DATA_TABLE_REQUEST) + FAILURE_CALLS, actual = glue.calledOverrides)
        assertNull(actual = ScenarioStateContext.latestResponse)
    }

    @Test
    internal fun `form data request passes through every override and stores the response`() {
        val glue = createGlue()
        ScenarioStateContext.uriPath = "/api/upload"

        glue.sendFormData(dataTable = dataTableOf(listOf("name", "Alpha")), authorized = false)

        assertEquals(expected = SUCCESS_CALLS, actual = glue.calledOverrides)
        val request = receivedRequests.single()
        assertEquals(expected = "/api/upload", actual = request["path"])
        assertTrue(
            actual = request["contentType"].orEmpty().startsWith(prefix = "multipart/form-data"),
            message = "Content type was ${request["contentType"]}"
        )
        assertTrue(
            actual = request["body"].orEmpty().contains(other = "Alpha"),
            message = "Body was ${request["body"]}"
        )
        assertStoredResponse()
    }

    @Test
    internal fun `url encoded request passes through every override and stores the response`() {
        val glue = createGlue()
        ScenarioStateContext.uriPath = "/api/form"

        glue.sendUrlEncoded(
            dataTable = dataTableOf(listOf("Key", "Value"), listOf("name", "Alpha")),
            authorized = false
        )

        assertEquals(expected = SUCCESS_CALLS, actual = glue.calledOverrides)
        val request = receivedRequests.single()
        assertEquals(expected = "/api/form", actual = request["path"])
        assertEquals(expected = "name=Alpha", actual = request["body"])
        assertStoredResponse()
    }

    @Test
    internal fun `exchange sends the consumer headers and returns the response without storing it`() {
        val glue = createGlue()
        val headers = HttpHeaders()
        headers.add(CUSTOM_HEADER, "custom-value")

        val response = glue.sendWithOwnHeaders(httpMethod = HttpMethod.GET, path = "/api/direct", headers = headers)

        assertEquals(expected = HttpStatus.CREATED, actual = response.statusCode)
        assertEquals(expected = RESPONSE_BODY, actual = response.body)
        assertEquals(expected = "custom-value", actual = receivedRequests.single()["custom"])
        assertNull(actual = ScenarioStateContext.latestResponse)
    }

    @Test
    internal fun `creating a glue outside Spring loads the configured context values and the default bearer token`() {
        val glue = createGlue()

        assertConfiguredStateLoaded(glue = glue)
        assertNull(actual = glue.springEnvironment())
    }

    @Test
    internal fun `creating a glue loads the configured state again after the context reset sentence`() {
        val properties = bddProperties()
        createGlue(properties = properties)
        GivenRESTStateGlue(jsonUtils = jsonUtils(properties = properties), bddProperties = properties)
            .givenThatStoredDataInContextMapHasBeenReset()
        ScenarioStateContext.reset()
        // Blank tokens prove that the next glue sets them, not the reset that restores the default.
        ScenarioStateContext.defaultBearerToken = ""
        ScenarioStateContext.bearerToken = null
        assertTrue(actual = ScenarioStateContext.scenarioContextMap.isEmpty())

        val glue = createGlue(properties = properties)

        assertConfiguredStateLoaded(glue = glue)
    }

    private fun assertConfiguredStateLoaded(glue: ExtensionRestGlue) {
        assertEquals(expected = DEFAULT_TOKEN, actual = glue.defaultBearerTokenSetDuringInit)
        assertEquals(expected = "items", actual = ScenarioStateContext.scenarioContextMap["resource"])
        assertEquals(expected = DEFAULT_TOKEN, actual = ScenarioStateContext.defaultBearerToken)
        assertEquals(expected = DEFAULT_TOKEN, actual = ScenarioStateContext.bearerToken)
    }

    private fun assertStoredResponse() {
        val stored = ScenarioStateContext.latestResponse
        assertEquals(expected = HttpStatus.CREATED, actual = stored?.statusCode)
        assertEquals(expected = RESPONSE_BODY, actual = stored?.body)
    }

    private fun createGlue(properties: BddProperties = bddProperties()): ExtensionRestGlue {
        return ExtensionRestGlue(
            jsonUtils = jsonUtils(properties = properties),
            bddProperties = properties,
            restClient = BddRestClient(bddProperties = properties)
        )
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
            authorization = BddProperties.Authorization(
                bearerToken = BddProperties.Authorization.AuthorizationBearer(default = DEFAULT_TOKEN)
            ),
            proxy = null,
            server = BddProperties.Server(
                protocol = "http",
                host = "localhost",
                port = server.address.port.toString()
            ),
            ssl = null,
            scenarioContext = mapOf("resource" to "items")
        )
    }

    private fun dataTableOf(vararg rows: List<String>): DataTable {
        return DataTable.create(
            rows.toList(),
            DataTableTypeRegistryTableConverter(DataTableTypeRegistry(Locale.ENGLISH))
        )
    }

    // The context is a JVM-wide singleton: start and leave every test as a fresh scenario would.
    private fun clearScenarioState() {
        ScenarioStateContext.reset()
        ScenarioStateContext.scenarioContextMap = HashMap()
        ScenarioStateContext.defaultBearerToken = ""
        ScenarioStateContext.bearerToken = null
        ScenarioStateContext.uriPath = ""
    }

    private companion object {
        private const val DEFAULT_TOKEN = "default-token"
        private const val CUSTOM_HEADER = "X-Consumer"
        private const val RESPONSE_BODY = """{"stored":true}"""
        private const val BROKEN_PATH = "/broken"
        private const val DATA_TABLE_REQUEST = "executeRequest(dataTable)"
        private val SUCCESS_CALLS = listOf("preparePath", "targetUrlFor", "setLatestResponse")
        private val FAILURE_CALLS = listOf("preparePath", "targetUrlFor", "handleRestError")
    }
}
