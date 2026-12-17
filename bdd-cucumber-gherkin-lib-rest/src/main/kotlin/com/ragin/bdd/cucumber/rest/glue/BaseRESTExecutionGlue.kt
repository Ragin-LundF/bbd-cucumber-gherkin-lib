package com.ragin.bdd.cucumber.rest.glue

import com.ragin.bdd.cucumber.config.BddProperties
import com.ragin.bdd.cucumber.constants.BddReportConstants.Markers
import com.ragin.bdd.cucumber.core.BaseCucumberCore
import com.ragin.bdd.cucumber.core.ScenarioStateContext
import com.ragin.bdd.cucumber.core.ScenarioStateContext.editableBody
import com.ragin.bdd.cucumber.core.ScenarioStateContext.resolveEntry
import com.ragin.bdd.cucumber.core.ScenarioStateContext.scenarioContextFileMap
import com.ragin.bdd.cucumber.core.ScenarioStateContext.scenarioContextMap
import com.ragin.bdd.cucumber.core.ScenarioStateContext.uriPath
import com.ragin.bdd.cucumber.rest.extensions.asMultiValueMap
import com.ragin.bdd.cucumber.rest.httpclient.BddRestClient
import com.ragin.bdd.cucumber.rest.utils.RequestLoggerUtils
import com.ragin.bdd.cucumber.rest.utils.ServiceUrlResolver
import com.ragin.bdd.cucumber.rest.utils.UrlUtils
import com.ragin.bdd.cucumber.rest.utils.receivedResponse
import com.ragin.bdd.cucumber.utils.BddJsonUtils
import com.ragin.bdd.cucumber.utils.RESTCommunicationUtils.createHTTPHeader
import com.ragin.bdd.cucumber.utils.RESTCommunicationUtils.prepareDynamicURLWithDataTable
import io.cucumber.datatable.DataTable
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.core.env.Environment
import org.springframework.core.io.ByteArrayResource
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.http.MediaType.MULTIPART_FORM_DATA
import org.springframework.http.ResponseEntity
import org.springframework.util.LinkedMultiValueMap
import org.springframework.util.MultiValueMap
import org.springframework.web.client.HttpServerErrorException
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

abstract class BaseRESTExecutionGlue(
    jsonUtils: BddJsonUtils,
    bddProperties: BddProperties,
    val restClient: BddRestClient
) : BaseCucumberCore(
    jsonUtils = jsonUtils,
    bddProperties = bddProperties
) {
    /**
     * Nullable and not `lateinit` on purpose: a glue class that is constructed outside of Spring
     * must keep working. A missing environment means that no service is discovered, which falls
     * back to resolving URLs from `cucumbertest.server.*` alone.
     */
    @Autowired(required = false)
    protected var environment: Environment? = null
    private val requestLogger = RequestLoggerUtils(options = bddProperties.logging)

    private val serviceUrlResolver: ServiceUrlResolver? by lazy {
        environment?.let { resolvedEnvironment ->
            ServiceUrlResolver(environment = resolvedEnvironment, bddProperties = bddProperties)
        }
    }

    init {
        // init ScenarioContext
        bddProperties.scenarioContext.let { scenarioContextMap.putAll(it) }
        if (bddProperties.authorization?.bearerToken?.default.isNullOrEmpty().not()) {
            setDefaultBearerToken(
                defaultBearerToken = bddProperties.authorization!!.bearerToken.default
            )
        }

        // Builds a new client only if the proxy changed since the last build.
        restClient.rebuild()
    }

    protected fun setLatestResponse(latestResponse: ResponseEntity<String>?) {
        ScenarioStateContext.latestResponse = latestResponse
    }

    /**
     * Executes a request with given httpMethod
     *
     * @param httpMethod    HttpMethod of the request
     * @param authorized    should the request execute authorized or unauthorized (true = authorized)
     */
    protected fun executeRequest(httpMethod: HttpMethod, authorized: Boolean) {
        executeRequest(
            dataTable = DataTable.emptyDataTable(),
            httpMethod = httpMethod,
            authorized = authorized
        )
    }

    /**
     * Executes a call with dynamic URL and replaces dynamic values with data from DataTable.
     *
     * @param dataTable     DataTable which contains dynamic values mapping. If null, no URI parameter will be mapped.
     * @param httpMethod    HttpMethod of the request
     * @param authorized    should the request execute authorized or unauthorized (true = authorized)
     */
    protected fun executeRequest(
        dataTable: DataTable,
        httpMethod: HttpMethod,
        authorized: Boolean
    ) {
        // Prepare a path with dynamic URLs from datatable
        val path = preparePath(dataTable = dataTable)

        // Prepare headers
        val headers = createHTTPHeader(addAuthorisation = authorized)

        val body: String? = editableBody

        val requestBody = body.takeIf { httpMethod != HttpMethod.GET && !it.isNullOrEmpty() }
        // Resolved outside of runCatching so that a configuration error surfaces as itself instead
        // of being turned into a missing response by handleRestError.
        val targetUrl = targetUrlFor(path = path)
        requestLogger.logRequest(httpMethod = httpMethod, url = targetUrl, body = body, headers = headers)

        sendAndStoreResponse(httpMethod = httpMethod, url = targetUrl, headers = headers, body = requestBody)
    }

    /**
     * Executes a multipart/form data post request with dynamic URL and replaces dynamic
     * values with data from DataTable.
     *
     * @param dataTable     DataTable which contains the form data
     * @param authorized    should the request execute authorized or unauthorized (true = authorized)
     */
    protected fun executeFormDataRequest(dataTable: DataTable, authorized: Boolean) {
        val path = preparePath(dataTable = DataTable.emptyDataTable())

        // Prepare headers
        val headers = createHTTPHeader(addAuthorisation = authorized)
        headers.contentType = MULTIPART_FORM_DATA

        val formDataMap: MultiValueMap<String, Any> = LinkedMultiValueMap()
        dataTable.asMultiValueMap().forEach { entry ->
            for (entryItem in entry.value) {
                val resolvedEntry = resolveEntry(key = entryItem)
                val byteArray = scenarioContextFileMap[entryItem]
                if (byteArray != null) {
                    formDataMap.add(
                        entry.key,
                        object : ByteArrayResource(byteArray) {
                            override fun getFilename(): String {
                                return resolvedEntry
                            }
                        }
                    )
                } else {
                    formDataMap.add(entry.key, resolvedEntry)
                }
            }
        }

        // Resolved outside of runCatching so that a configuration error surfaces as itself instead
        // of being turned into a missing response by handleRestError.
        val targetUrl = targetUrlFor(path = path)
        requestLogger.logRequest(httpMethod = HttpMethod.POST, url = targetUrl, headers = headers)

        sendAndStoreResponse(httpMethod = HttpMethod.POST, url = targetUrl, headers = headers, body = formDataMap)
    }

    /**
     * Executes an application/x-www-form-urlencoded data post request with dynamic values with data from DataTable.
     *
     * @param dataTable     DataTable which contains the form-urlencoded data
     * @param authorized    should the request execute authorized or unauthorized (true = authorized)
     */
    protected fun executeUrlEncodedRequest(dataTable: DataTable, authorized: Boolean) {
        // Prepare a path with dynamic URLs from datatable
        val path = preparePath(dataTable = dataTable)

        // Prepare headers
        val headers = createHTTPHeader(addAuthorisation = authorized)
        headers.contentType = MediaType.APPLICATION_FORM_URLENCODED

        val dataTableRowList = dataTable.asMaps(String::class.java, String::class.java)
        val map: MultiValueMap<String, String> = LinkedMultiValueMap()
        dataTableRowList.forEach { list ->
            if (!list["Value"].isNullOrEmpty()) {
                val key = scenarioContextMap[list["Key"]] ?: list["Key"]
                val value = scenarioContextMap[list["Value"]] ?: list["Value"]
                if (!key.isNullOrEmpty() && !value.isNullOrEmpty()) {
                    map.add(key, value)
                }
            }
        }

        // Resolved outside of runCatching so that a configuration error surfaces as itself instead
        // of being turned into a missing response by handleRestError.
        val targetUrl = targetUrlFor(path = path)
        requestLogger.logRequest(
            httpMethod = HttpMethod.POST,
            url = targetUrl,
            headers = headers,
            encodedDataMap = map
        )

        sendAndStoreResponse(httpMethod = HttpMethod.POST, url = targetUrl, headers = headers, body = map)
    }

    /**
     * Sends the prepared request (path from `uriPath`, body from `editableBody`) until the response has the
     * expected status code and, if given, a body equal to [expectedBody]. Uses the polling configuration of the
     * scenario: at most `numberOfPolls` attempts, `pollEverySeconds` apart. With 0 attempts configured, it only
     * checks the latest response. Fails if polling is not configured (`numberOfPolls` not set).
     *
     * Final on purpose: it calls the open `executeRequest` for each attempt, but adds no override point of its own.
     *
     * @param httpMethod            HttpMethod of the request
     * @param authorized            should the request execute authorized or unauthorized (true = authorized)
     * @param expectedStatusCode    status code the response must have
     * @param expectedBody          JSON the response body must be equal to, or `null`/empty to check the status only
     * @throws AssertionError       if polling is not configured
     * @throws Throwable            if no attempt matched: the error of the last attempt (usually an AssertionError)
     */
    protected final fun executePollRequestUntilResponseIsEqual(
        httpMethod: HttpMethod,
        authorized: Boolean,
        expectedStatusCode: Int,
        expectedBody: String? = null
    ) {
        assertNotEquals(
            actual = ScenarioStateContext.polling.numberOfPolls,
            illegal = -1,
            message = "Please configure max number of polls!"
        )

        val maximumPolls = ScenarioStateContext.polling.numberOfPolls
        var attempts = 0
        var mismatch: Throwable? = null
        while (attempts < maximumPolls) {
            if (attempts > 0) {
                TimeUnit.SECONDS.sleep(ScenarioStateContext.polling.pollEverySeconds)
            }
            attempts++
            executeRequest(
                httpMethod = httpMethod,
                authorized = authorized
            )
            requestLogger.logPollAttempt(attempt = attempts, maximumAttempts = maximumPolls)

            mismatch = runCatching {
                assertResponseMatches(expectedStatusCode = expectedStatusCode, expectedBody = expectedBody)
            }.exceptionOrNull()
            if (mismatch == null) {
                break
            }
        }

        reporter.summary(line = "${Markers.POLL} polling finished after $attempts of $maximumPolls attempts")

        // No attempt configured: check the latest response once.
        if (attempts == 0) {
            assertResponseMatches(expectedStatusCode = expectedStatusCode, expectedBody = expectedBody)
        }
        mismatch?.let { throw it }
    }

    private fun assertResponseMatches(expectedStatusCode: Int, expectedBody: String?) {
        if (!expectedBody.isNullOrEmpty()) {
            assertJSONisEqual(
                expected = expectedBody,
                actual = receivedResponse().body
            )
        }
        val actualStatusCode = receivedResponse().statusCode.value()
        assertEquals(
            expected = expectedStatusCode,
            actual = actualStatusCode,
            message = "Expected status code $expectedStatusCode but was $actualStatusCode"
        )
    }

    private fun sendAndStoreResponse(httpMethod: HttpMethod, url: String, headers: HttpHeaders, body: Any?) {
        // A call that fails without a response must not leave the previous one behind. Cleared directly, not via
        // the open setLatestResponse, so overrides see no extra call.
        ScenarioStateContext.latestResponse = null
        val startedAt = System.currentTimeMillis()
        runCatching {
            setLatestResponse(
                latestResponse = exchange(httpMethod = httpMethod, url = url, headers = headers, body = body)
            )
        }.onFailure { error ->
            handleRestError(error = error)
        }
        requestLogger.logResponse(durationMillis = System.currentTimeMillis() - startedAt)
    }

    /**
     * Sends the request and returns the response whatever its status, so that a 4xx or 5xx is
     * checked by the steps instead of failing the call.
     *
     * Not the reified Kotlin extensions of the client: inlined into a lambda, Kotlin generates a class that
     * the JVM rejects on getDeclaringClass(), which Cucumber 8 calls for every glue class.
     *
     * @param body  request body, or `null` to send none
     */
    protected fun exchange(
        httpMethod: HttpMethod,
        url: String,
        headers: HttpHeaders,
        body: Any?
    ): ResponseEntity<String> {
        val request = restClient.client.method(httpMethod).uri(url).headers { it.addAll(headers) }
        if (body != null) {
            request.body(body)
        }
        return request.exchangeForRequiredValue { _, response ->
            ResponseEntity(response.bodyTo(String::class.java), response.headers, response.statusCode)
        }
    }

    /**
     * Builds the URL the request is sent to.
     *
     * The service is picked from the path or from the service the scenario selected explicitly.
     * When no service matches, the URL is built from `cucumbertest.server.*` exactly as before,
     * which keeps a relative path relative so that the REST client resolves it against the
     * application under test.
     *
     * @param path  requested path with all placeholders already replaced
     * @return absolute or relative URL to call
     */
    protected fun targetUrlFor(path: String): String {
        val service = serviceUrlResolver?.resolveFor(
            relativePath = UrlUtils.appendPathElements(path = "", ScenarioStateContext.urlBasePath, path),
            explicitServiceName = ScenarioStateContext.serviceName
        )

        if (service != null) {
            return UrlUtils.fullURLFor(
                path = path,
                protocol = service.protocol,
                host = service.host,
                port = service.port,
                servicePath = service.basePath
            )
        }

        return UrlUtils.fullURLFor(
            path = path,
            protocol = bddProperties.server?.protocol,
            host = bddProperties.server?.host,
            port = bddProperties.server?.port
        )
    }

    protected fun preparePath(dataTable: DataTable): String {
        val path: String = if (!dataTable.isEmpty) {
            prepareDynamicURLWithDataTable(dataTable = dataTable)
        } else {
            uriPath
        }

        return UrlUtils.replacePathPlaceholders(path = resolveEntry(key = path))
    }

    protected fun handleRestError(error: Throwable) {
        when (error) {
            is HttpServerErrorException ->
                setLatestResponse(
                    latestResponse = ResponseEntity(
                        error.responseBodyAsString,
                        error.statusCode
                    )
                )

            else -> log.error(throwable = error) { "Error during REST call execution" }
        }
    }

    companion object {
        private val log = KotlinLogging.logger { }
    }
}
