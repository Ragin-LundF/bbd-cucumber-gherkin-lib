package com.ragin.bdd.cucumbertests.extension

import com.ragin.bdd.cucumber.core.ScenarioStateContext
import com.ragin.bdd.cucumber.rest.executor.RestExecutor
import com.ragin.bdd.cucumber.rest.executor.RestExecutorHooks
import io.cucumber.datatable.DataTable
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.ResponseEntity

/**
 * Consumer hooks whose own `targetUrlFor` sends [ownPath] to [ownUrl] without the library behaviour; every other
 * hook uses the library behaviour of the [RestExecutor] that [executor] returns.
 */
internal class OwnTargetUrlHooks(
    private val executor: () -> RestExecutor,
    private val ownPath: String,
    private val ownUrl: String
) : RestExecutorHooks {
    override fun preparePath(dataTable: DataTable): String {
        return executor().defaultPreparePath(dataTable = dataTable)
    }

    override fun targetUrlFor(path: String): String {
        return if (path == ownPath) ownUrl else executor().defaultTargetUrlFor(path = path)
    }

    override fun setLatestResponse(latestResponse: ResponseEntity<String>?) {
        ScenarioStateContext.latestResponse = latestResponse
    }

    override fun handleRestError(error: Throwable) {
        executor().defaultHandleRestError(error = error)
    }

    override fun exchange(
        httpMethod: HttpMethod,
        url: String,
        headers: HttpHeaders,
        body: Any?
    ): ResponseEntity<String> {
        return executor().defaultExchange(httpMethod = httpMethod, url = url, headers = headers, body = body)
    }

    override fun executeRequest(httpMethod: HttpMethod, authorized: Boolean) {
        executor().execute(httpMethod = httpMethod, authorized = authorized)
    }

    override fun assertJsonEquals(expected: String?, actual: String?) {
        error("not used by these hooks' tests")
    }
}
