package com.ragin.bdd.cucumbertests.extension

import com.ragin.bdd.cucumber.config.BddProperties
import com.ragin.bdd.cucumber.rest.glue.BaseRESTExecutionGlue
import com.ragin.bdd.cucumber.rest.httpclient.BddRestClient
import com.ragin.bdd.cucumber.utils.BddJsonUtils
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity

/**
 * Consumer glue that overrides the members the library calls back during a request and a poll, and records the
 * calls, so that tests can prove each override takes effect.
 */
class DispatchRecordingRestGlue(
    jsonUtils: BddJsonUtils,
    bddProperties: BddProperties,
    restClient: BddRestClient,
    private val exchangeFailure: Throwable? = null
) : BaseRESTExecutionGlue(
    jsonUtils = jsonUtils,
    bddProperties = bddProperties,
    restClient = restClient
) {
    val calledOverrides = mutableListOf<String>()

    fun send() {
        executeRequest(httpMethod = HttpMethod.GET, authorized = false)
    }

    fun pollUntilOk(expectedBody: String) {
        executePollRequestUntilResponseIsEqual(
            httpMethod = HttpMethod.GET,
            authorized = false,
            expectedStatusCode = HttpStatus.OK.value(),
            expectedBody = expectedBody
        )
    }

    override fun executeRequest(httpMethod: HttpMethod, authorized: Boolean) {
        calledOverrides += "executeRequest"
        super.executeRequest(httpMethod = httpMethod, authorized = authorized)
    }

    override fun exchange(
        httpMethod: HttpMethod,
        url: String,
        headers: HttpHeaders,
        body: Any?
    ): ResponseEntity<String> {
        calledOverrides += "exchange"
        exchangeFailure?.let { throw it }
        return super.exchange(httpMethod = httpMethod, url = url, headers = headers, body = body)
    }

    override fun setLatestResponse(latestResponse: ResponseEntity<String>?) {
        calledOverrides += "setLatestResponse"
        super.setLatestResponse(latestResponse = latestResponse)
    }

    override fun assertJSONisEqual(expected: String?, actual: String?) {
        calledOverrides += "assertJSONisEqual"
        super.assertJSONisEqual(expected = expected, actual = actual)
    }
}
