package com.ragin.bdd.cucumber.rest.glue

import com.ragin.bdd.cucumber.config.BddProperties
import com.ragin.bdd.cucumber.core.BaseCucumberCore
import com.ragin.bdd.cucumber.core.ScenarioStateContext
import com.ragin.bdd.cucumber.core.ScenarioStateContext.scenarioContextMap
import com.ragin.bdd.cucumber.rest.executor.RestExecutor
import com.ragin.bdd.cucumber.rest.executor.RestExecutorHooks
import com.ragin.bdd.cucumber.rest.httpclient.BddRestClient
import com.ragin.bdd.cucumber.utils.BddJsonUtils
import io.cucumber.datatable.DataTable
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.core.env.Environment
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.ResponseEntity

// abstract on purpose: a base for glue classes, never glue itself; making it concrete would change the public ABI
@Suppress("AbstractClassCanBeConcreteClass")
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

    // Lazy: `environment` is field-injected after construction.
    private val restExecutor by lazy {
        RestExecutor(
            restClient = restClient,
            bddProperties = bddProperties,
            jsonUtils = jsonUtils,
            environment = { environment },
            hooks = glueHooks()
        )
    }

    init {
        // init ScenarioContext
        bddProperties.scenarioContext.let { scenarioContextMap.putAll(it) }
        if (bddProperties.authorization?.bearerToken?.default.isNullOrEmpty().not()) {
            setDefaultBearerToken(
                defaultBearerToken = bddProperties.authorization?.bearerToken?.default
            )
        }

        // Drops the built clients if the proxy changed; the next request builds them again.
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
        restExecutor.execute(httpMethod = httpMethod, authorized = authorized, dataTable = dataTable)
    }

    /**
     * Executes a multipart/form data post request with dynamic URL and replaces dynamic
     * values with data from DataTable.
     *
     * @param dataTable     DataTable which contains the form data
     * @param authorized    should the request execute authorized or unauthorized (true = authorized)
     */
    protected fun executeFormDataRequest(dataTable: DataTable, authorized: Boolean) {
        restExecutor.executeFormData(dataTable = dataTable, authorized = authorized)
    }

    /**
     * Executes an application/x-www-form-urlencoded data post request with dynamic values with data from DataTable.
     *
     * @param dataTable     DataTable which contains the form-urlencoded data
     * @param authorized    should the request execute authorized or unauthorized (true = authorized)
     */
    protected fun executeUrlEncodedRequest(dataTable: DataTable, authorized: Boolean) {
        restExecutor.executeUrlEncoded(dataTable = dataTable, authorized = authorized)
    }

    /**
     * Sends the prepared request until the response matches, see [RestExecutor.poll].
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
        restExecutor.poll(
            httpMethod = httpMethod,
            authorized = authorized,
            expectedStatusCode = expectedStatusCode,
            expectedBody = expectedBody
        )
    }

    /**
     * Sends the request and returns the response whatever its status, see [RestExecutor.defaultExchange].
     *
     * @param body  request body, or `null` to send none
     */
    protected fun exchange(
        httpMethod: HttpMethod,
        url: String,
        headers: HttpHeaders,
        body: Any?
    ): ResponseEntity<String> {
        return restExecutor.defaultExchange(httpMethod = httpMethod, url = url, headers = headers, body = body)
    }

    /**
     * Builds the URL the request is sent to, see [RestExecutor.defaultTargetUrlFor].
     *
     * @param path  requested path with all placeholders already replaced
     * @return absolute or relative URL to call
     */
    protected fun targetUrlFor(path: String): String {
        return restExecutor.defaultTargetUrlFor(path = path)
    }

    protected fun preparePath(dataTable: DataTable): String {
        return restExecutor.defaultPreparePath(dataTable = dataTable)
    }

    protected fun handleRestError(error: Throwable) {
        restExecutor.defaultHandleRestError(error = error)
    }

    /**
     * Forwards every hook to this glue's own, possibly overridden, member. An object expression, not a nested
     * class: the architecture rules treat every class in the glue package as a glue class.
     */
    private fun glueHooks(): RestExecutorHooks {
        return object : RestExecutorHooks {
            override fun preparePath(dataTable: DataTable): String {
                return this@BaseRESTExecutionGlue.preparePath(dataTable = dataTable)
            }

            override fun targetUrlFor(path: String): String {
                return this@BaseRESTExecutionGlue.targetUrlFor(path = path)
            }

            override fun setLatestResponse(latestResponse: ResponseEntity<String>?) {
                this@BaseRESTExecutionGlue.setLatestResponse(latestResponse = latestResponse)
            }

            override fun handleRestError(error: Throwable) {
                this@BaseRESTExecutionGlue.handleRestError(error = error)
            }

            override fun exchange(
                httpMethod: HttpMethod,
                url: String,
                headers: HttpHeaders,
                body: Any?
            ): ResponseEntity<String> {
                return this@BaseRESTExecutionGlue.exchange(
                    httpMethod = httpMethod,
                    url = url,
                    headers = headers,
                    body = body
                )
            }

            override fun executeRequest(httpMethod: HttpMethod, authorized: Boolean) {
                this@BaseRESTExecutionGlue.executeRequest(httpMethod = httpMethod, authorized = authorized)
            }

            override fun assertJsonEquals(expected: String?, actual: String?) {
                assertJSONisEqual(expected = expected, actual = actual)
            }
        }
    }

    // Empty, but public in released versions: removing it would break the binary API.
    companion object
}
