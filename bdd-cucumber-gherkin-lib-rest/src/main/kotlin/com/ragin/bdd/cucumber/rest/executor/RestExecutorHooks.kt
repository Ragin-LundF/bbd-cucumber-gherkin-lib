package com.ragin.bdd.cucumber.rest.executor

import io.cucumber.datatable.DataTable
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.ResponseEntity

/**
 * The points where the [RestExecutor] calls back into the glue, so glue overrides keep working.
 *
 * For the library behaviour of a hook, an implementation delegates to [RestExecutor.defaultPreparePath],
 * [RestExecutor.defaultTargetUrlFor], [RestExecutor.defaultHandleRestError] or [RestExecutor.defaultExchange].
 * The other three have no `default*` function: store the response in `ScenarioStateContext.latestResponse`,
 * call [RestExecutor.execute], or compare with `BddJsonUtils.assertJsonEquals`.
 */
interface RestExecutorHooks {
    /**
     * @return the request path with all placeholders replaced
     */
    fun preparePath(dataTable: DataTable): String

    /**
     * @return absolute or relative URL to call for [path]
     */
    fun targetUrlFor(path: String): String

    /**
     * Stores the response of the last call.
     */
    fun setLatestResponse(latestResponse: ResponseEntity<String>?)

    /**
     * Handles an error of a call that returned no response.
     */
    fun handleRestError(error: Throwable)

    /**
     * Sends the request and returns the response whatever its status.
     */
    fun exchange(httpMethod: HttpMethod, url: String, headers: HttpHeaders, body: Any?): ResponseEntity<String>

    /**
     * Sends the prepared request once; called by [RestExecutor.poll] for each attempt.
     */
    fun executeRequest(httpMethod: HttpMethod, authorized: Boolean)

    /**
     * Asserts that two JSON documents are equal; called by [RestExecutor.poll] to compare the body.
     */
    fun assertJsonEquals(expected: String?, actual: String?)
}
