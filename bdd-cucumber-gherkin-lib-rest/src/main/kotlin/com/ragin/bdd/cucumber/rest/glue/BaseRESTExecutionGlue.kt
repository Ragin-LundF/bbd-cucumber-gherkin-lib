package com.ragin.bdd.cucumber.rest.glue

import com.ragin.bdd.cucumber.config.BddProperties
import com.ragin.bdd.cucumber.core.BaseCucumberCore
import com.ragin.bdd.cucumber.core.ScenarioStateContext
import com.ragin.bdd.cucumber.core.ScenarioStateContext.editableBody
import com.ragin.bdd.cucumber.core.ScenarioStateContext.scenarioContextFileMap
import com.ragin.bdd.cucumber.core.ScenarioStateContext.scenarioContextMap
import com.ragin.bdd.cucumber.core.ScenarioStateContext.uriPath
import com.ragin.bdd.cucumber.rest.extensions.asMultiValueMap
import com.ragin.bdd.cucumber.rest.httpclient.BddRestClient
import com.ragin.bdd.cucumber.rest.utils.RequestLoggerUtils
import com.ragin.bdd.cucumber.rest.utils.ServiceUrlResolver
import com.ragin.bdd.cucumber.rest.utils.UrlUtils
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

        // A new request factory per scenario, so that a proxy of the previous scenario is not kept.
        // https://stackoverflow.com/questions/16748969/java-net-httpretryexception-cannot-retry-due-to-server-authentication-in-strea
        // https://github.com/spring-projects/spring-framework/issues/14004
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

        val startedAt = System.currentTimeMillis()
        runCatching {
            setLatestResponse(
                latestResponse = exchange(
                    httpMethod = httpMethod,
                    url = targetUrl,
                    headers = headers,
                    body = requestBody
                )
            )
        }.onFailure { error ->
            handleRestError(error = error)
        }
        requestLogger.logResponse(durationMillis = System.currentTimeMillis() - startedAt)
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
                val scenarioContextMapValue = scenarioContextMap[entryItem]
                val byteArray = scenarioContextFileMap[entryItem]
                if (byteArray != null) {
                    formDataMap.add(
                        entry.key,
                        object : ByteArrayResource(byteArray) {
                            override fun getFilename(): String {
                                return scenarioContextMapValue ?: entryItem
                            }
                        }
                    )
                } else {
                    formDataMap.add(entry.key, scenarioContextMapValue ?: entryItem)
                }
            }
        }

        // Resolved outside of runCatching so that a configuration error surfaces as itself instead
        // of being turned into a missing response by handleRestError.
        val targetUrl = targetUrlFor(path = path)
        requestLogger.logRequest(httpMethod = HttpMethod.POST, url = targetUrl, headers = headers)

        val startedAt = System.currentTimeMillis()
        runCatching {
            setLatestResponse(
                latestResponse = exchange(
                    httpMethod = HttpMethod.POST,
                    url = targetUrl,
                    headers = headers,
                    body = formDataMap
                )
            )
        }.onFailure { error ->
            handleRestError(error = error)
        }
        requestLogger.logResponse(durationMillis = System.currentTimeMillis() - startedAt)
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

        val startedAt = System.currentTimeMillis()
        runCatching {
            setLatestResponse(
                latestResponse = exchange(httpMethod = HttpMethod.POST, url = targetUrl, headers = headers, body = map)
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
        var path: String = if (!dataTable.isEmpty) {
            prepareDynamicURLWithDataTable(dataTable = dataTable)
        } else {
            uriPath
        }

        val resolvedUri = scenarioContextMap[path]
        if (resolvedUri != null) {
            path = resolvedUri
        }

        return UrlUtils.replacePathPlaceholders(path = path)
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
