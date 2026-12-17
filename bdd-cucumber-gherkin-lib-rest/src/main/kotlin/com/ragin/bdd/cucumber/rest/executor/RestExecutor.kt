package com.ragin.bdd.cucumber.rest.executor

import com.ragin.bdd.cucumber.config.BddProperties
import com.ragin.bdd.cucumber.constants.BddReportConstants.Markers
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
import com.ragin.bdd.cucumber.rest.utils.replaceContextPlaceholders
import com.ragin.bdd.cucumber.utils.BddJsonUtils
import com.ragin.bdd.cucumber.utils.RESTCommunicationUtils.createHTTPHeader
import com.ragin.bdd.cucumber.utils.RESTCommunicationUtils.prepareDynamicURLWithDataTable
import com.ragin.bdd.cucumber.utils.ScenarioReporter
import io.cucumber.datatable.DataTable
import io.github.oshai.kotlinlogging.KotlinLogging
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

/**
 * Sends the REST requests of a scenario and stores the response in the [ScenarioStateContext].
 *
 * Usable without a glue class. `BaseRESTExecutionGlue` creates one and passes [hooks], so that its open members
 * keep taking effect.
 *
 * @param environment   provides the Spring environment for service discovery; `null` resolves URLs from
 *                      `cucumbertest.server.*` alone. Read on the first request, not at construction.
 * @param hooks         override points, or `null` for the library behaviour throughout
 */
class RestExecutor(
    private val restClient: BddRestClient,
    private val bddProperties: BddProperties,
    private val jsonUtils: BddJsonUtils,
    private val environment: () -> Environment?,
    hooks: RestExecutorHooks? = null
) {
    private val hooks: RestExecutorHooks = hooks ?: LibraryHooks()
    private val requestLogger = RequestLoggerUtils(options = bddProperties.logging)
    private val reporter = ScenarioReporter(options = bddProperties.logging)

    private val serviceUrlResolver: ServiceUrlResolver? by lazy {
        environment()?.let { resolvedEnvironment ->
            ServiceUrlResolver(environment = resolvedEnvironment, bddProperties = bddProperties)
        }
    }

    /**
     * Executes a call with dynamic URL and replaces dynamic values with data from DataTable.
     *
     * @param httpMethod    HttpMethod of the request
     * @param authorized    should the request execute authorized or unauthorized (true = authorized)
     * @param dataTable     DataTable which contains dynamic values mapping. If empty, the path is taken from `uriPath`.
     */
    fun execute(httpMethod: HttpMethod, authorized: Boolean, dataTable: DataTable = DataTable.emptyDataTable()) {
        // Prepare a path with dynamic URLs from datatable
        val path = hooks.preparePath(dataTable = dataTable)

        // Prepare headers
        val headers = createHTTPHeader(addAuthorisation = authorized)

        // Resolved per send: the stored body keeps its placeholders for later calls.
        val body: String? = editableBody?.let { replaceContextPlaceholders(text = it) }

        val requestBody = body.takeIf { httpMethod != HttpMethod.GET && !it.isNullOrEmpty() }
        // Resolved outside of runCatching so that a configuration error surfaces as itself instead
        // of being turned into a missing response by handleRestError.
        perRequest {
            val targetUrl = hooks.targetUrlFor(path = path)
            requestLogger.logRequest(httpMethod = httpMethod, url = targetUrl, body = body, headers = headers)

            sendAndStoreResponse(httpMethod = httpMethod, url = targetUrl, headers = headers, body = requestBody)
        }
    }

    /**
     * Executes a multipart/form data post request to the path from `uriPath`.
     *
     * @param dataTable     DataTable which contains the form data
     * @param authorized    should the request execute authorized or unauthorized (true = authorized)
     */
    fun executeFormData(dataTable: DataTable, authorized: Boolean) {
        val path = hooks.preparePath(dataTable = DataTable.emptyDataTable())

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
        perRequest {
            val targetUrl = hooks.targetUrlFor(path = path)
            requestLogger.logRequest(httpMethod = HttpMethod.POST, url = targetUrl, headers = headers)

            sendAndStoreResponse(httpMethod = HttpMethod.POST, url = targetUrl, headers = headers, body = formDataMap)
        }
    }

    /**
     * Executes an application/x-www-form-urlencoded data post request with dynamic values with data from DataTable.
     *
     * @param dataTable     DataTable which contains the form-urlencoded data
     * @param authorized    should the request execute authorized or unauthorized (true = authorized)
     */
    fun executeUrlEncoded(dataTable: DataTable, authorized: Boolean) {
        // Prepare a path with dynamic URLs from datatable
        val path = hooks.preparePath(dataTable = dataTable)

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
        perRequest {
            val targetUrl = hooks.targetUrlFor(path = path)
            requestLogger.logRequest(
                httpMethod = HttpMethod.POST,
                url = targetUrl,
                headers = headers,
                encodedDataMap = map
            )

            sendAndStoreResponse(httpMethod = HttpMethod.POST, url = targetUrl, headers = headers, body = map)
        }
    }

    /**
     * Sends the prepared request (path from `uriPath`, body from `editableBody`) until the response has the
     * expected status code and, if given, a body equal to [expectedBody]. Uses the polling configuration of the
     * scenario: at most `numberOfPolls` attempts, `pollEverySeconds` apart. With 0 attempts configured, it only
     * checks the latest response. Fails if polling is not configured (`numberOfPolls` not set).
     *
     * @param httpMethod            HttpMethod of the request
     * @param authorized            should the request execute authorized or unauthorized (true = authorized)
     * @param expectedStatusCode    status code the response must have
     * @param expectedBody          JSON the response body must be equal to, or `null`/empty to check the status only
     * @throws AssertionError       if polling is not configured
     * @throws Throwable            if no attempt matched: the error of the last attempt (usually an AssertionError)
     */
    fun poll(httpMethod: HttpMethod, authorized: Boolean, expectedStatusCode: Int, expectedBody: String? = null) {
        assertNotEquals(
            actual = ScenarioStateContext.polling.numberOfPolls,
            illegal = -1,
            message = "Please configure max number of polls!"
        )

        val resolvedExpectedBody = expectedBody?.let { replaceContextPlaceholders(text = it) }
        val maximumPolls = ScenarioStateContext.polling.numberOfPolls
        var attempts = 0
        var mismatch: Throwable? = null
        while (attempts < maximumPolls) {
            if (attempts > 0) {
                TimeUnit.SECONDS.sleep(ScenarioStateContext.polling.pollEverySeconds)
            }
            attempts++
            hooks.executeRequest(httpMethod = httpMethod, authorized = authorized)
            requestLogger.logPollAttempt(attempt = attempts, maximumAttempts = maximumPolls)

            mismatch = runCatching {
                assertResponseMatches(expectedStatusCode = expectedStatusCode, expectedBody = resolvedExpectedBody)
            }.exceptionOrNull()
            if (mismatch == null) {
                break
            }
        }

        reporter.summary(line = "${Markers.POLL} polling finished after $attempts of $maximumPolls attempts")

        // No attempt configured: check the latest response once.
        if (attempts == 0) {
            assertResponseMatches(expectedStatusCode = expectedStatusCode, expectedBody = resolvedExpectedBody)
        }
        mismatch?.let { throw it }
    }

    /**
     * Drops the built clients if the proxy changed; the next request builds them again.
     */
    fun configureClient() {
        restClient.rebuild()
    }

    /**
     * Library behaviour of [RestExecutorHooks.preparePath]: the path from the DataTable, or `uriPath` if it is
     * empty, with context values and placeholders replaced.
     */
    fun defaultPreparePath(dataTable: DataTable): String {
        val path: String = if (!dataTable.isEmpty) {
            prepareDynamicURLWithDataTable(dataTable = dataTable)
        } else {
            uriPath
        }

        return UrlUtils.replacePathPlaceholders(path = resolveEntry(key = path))
    }

    /**
     * Library behaviour of [RestExecutorHooks.targetUrlFor].
     *
     * The service is picked from the path or from the service the scenario selected explicitly.
     * When no service matches, the URL is built from `cucumbertest.server.*` exactly as before,
     * which keeps a relative path relative so that the REST client resolves it against the
     * application under test.
     *
     * Also selects the client the service names under `cucumbertest.services.<name>.client` for the current
     * request only. An override of `targetUrlFor` that does not call this function sends with the client of the
     * client sentence or the default client.
     *
     * @param path  requested path with all placeholders already replaced
     * @return absolute or relative URL to call
     */
    fun defaultTargetUrlFor(path: String): String {
        val service = serviceUrlResolver?.resolveFor(
            relativePath = UrlUtils.appendPathElements(path = "", ScenarioStateContext.urlBasePath, path),
            explicitServiceName = ScenarioStateContext.serviceName
        )
        // Set here, where the service is resolved anyway, so that the request costs no second resolution.
        restClient.serviceClientName = service?.let { bddProperties.services[it.name]?.client }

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

    /**
     * Library behaviour of [RestExecutorHooks.handleRestError]: stores the response of a server error, logs
     * every other error.
     */
    fun defaultHandleRestError(error: Throwable) {
        when (error) {
            is HttpServerErrorException ->
                hooks.setLatestResponse(
                    latestResponse = ResponseEntity(
                        error.responseBodyAsString,
                        error.statusCode
                    )
                )

            else -> log.error(throwable = error) { "Error during REST call execution" }
        }
    }

    /**
     * Library behaviour of [RestExecutorHooks.exchange]: sends the request and returns the response whatever
     * its status, so that a 4xx or 5xx is checked by the steps instead of failing the call.
     *
     * Not the reified Kotlin extensions of the client: inlined into a lambda, Kotlin generates a class that
     * the JVM rejects on getDeclaringClass(), which Cucumber 8 calls for every glue class.
     *
     * @param body  request body, or `null` to send none
     */
    fun defaultExchange(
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

    private fun assertResponseMatches(expectedStatusCode: Int, expectedBody: String?) {
        if (!expectedBody.isNullOrEmpty()) {
            hooks.assertJsonEquals(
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

    /** Limits the client a service names to one request, also when building the URL or sending fails. */
    private inline fun perRequest(request: () -> Unit) {
        try {
            request()
        } finally {
            restClient.serviceClientName = null
        }
    }

    private fun sendAndStoreResponse(httpMethod: HttpMethod, url: String, headers: HttpHeaders, body: Any?) {
        // A call that fails without a response must not leave the previous one behind. Cleared directly, not via
        // the setLatestResponse hook, so overrides see no extra call.
        ScenarioStateContext.latestResponse = null
        val startedAt = System.currentTimeMillis()
        runCatching {
            hooks.setLatestResponse(
                latestResponse = hooks.exchange(httpMethod = httpMethod, url = url, headers = headers, body = body)
            )
        }.onFailure { error ->
            hooks.handleRestError(error = error)
        }
        requestLogger.logResponse(durationMillis = System.currentTimeMillis() - startedAt)
    }

    /** The library behaviour of every hook, for use without a glue class. */
    private inner class LibraryHooks : RestExecutorHooks {
        override fun preparePath(dataTable: DataTable): String {
            return defaultPreparePath(dataTable = dataTable)
        }

        override fun targetUrlFor(path: String): String {
            return defaultTargetUrlFor(path = path)
        }

        override fun setLatestResponse(latestResponse: ResponseEntity<String>?) {
            ScenarioStateContext.latestResponse = latestResponse
        }

        override fun handleRestError(error: Throwable) {
            defaultHandleRestError(error = error)
        }

        override fun exchange(
            httpMethod: HttpMethod,
            url: String,
            headers: HttpHeaders,
            body: Any?
        ): ResponseEntity<String> {
            return defaultExchange(httpMethod = httpMethod, url = url, headers = headers, body = body)
        }

        override fun executeRequest(httpMethod: HttpMethod, authorized: Boolean) {
            execute(httpMethod = httpMethod, authorized = authorized)
        }

        override fun assertJsonEquals(expected: String?, actual: String?) {
            jsonUtils.assertJsonEquals(expectedJSON = expected, actualJSON = actual)
        }
    }

    private companion object {
        // Old category of this log line, so that consumer log filters keep matching.
        private val log = KotlinLogging.logger(name = "com.ragin.bdd.cucumber.rest.glue.BaseRESTExecutionGlue")
    }
}
