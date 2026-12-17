package com.ragin.bdd.cucumbertests.extension

import com.ragin.bdd.cucumber.config.BddProperties
import com.ragin.bdd.cucumber.rest.glue.BaseRESTExecutionGlue
import com.ragin.bdd.cucumber.rest.httpclient.BddRestClient
import com.ragin.bdd.cucumber.utils.BddJsonUtils
import io.cucumber.datatable.DataTable
import org.springframework.core.env.Environment
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.ResponseEntity

/**
 * Glue as a consumer project writes it on top of [BaseRESTExecutionGlue]: it calls the protected
 * request functions directly and overrides the members that the library calls back.
 *
 * Kept compiling and green on purpose, so that refactorings of the base class cannot silently drop
 * a member or an override dispatch that consumers rely on.
 */
class ExtensionRestGlue(
    jsonUtils: BddJsonUtils,
    bddProperties: BddProperties,
    restClient: BddRestClient
) : BaseRESTExecutionGlue(
    jsonUtils = jsonUtils,
    bddProperties = bddProperties,
    restClient = restClient
) {
    val calledOverrides = mutableListOf<String>()

    // lateinit without initializer: the base init sets it through the override before this class's own
    // initializers run, and an initializer would overwrite it afterwards.
    lateinit var defaultBearerTokenSetDuringInit: String

    fun send(httpMethod: HttpMethod, authorized: Boolean) {
        executeRequest(httpMethod = httpMethod, authorized = authorized)
    }

    fun send(dataTable: DataTable, httpMethod: HttpMethod, authorized: Boolean) {
        executeRequest(dataTable = dataTable, httpMethod = httpMethod, authorized = authorized)
    }

    fun sendFormData(dataTable: DataTable, authorized: Boolean) {
        executeFormDataRequest(dataTable = dataTable, authorized = authorized)
    }

    fun sendUrlEncoded(dataTable: DataTable, authorized: Boolean) {
        executeUrlEncodedRequest(dataTable = dataTable, authorized = authorized)
    }

    fun sendWithOwnHeaders(httpMethod: HttpMethod, path: String, headers: HttpHeaders): ResponseEntity<String> {
        return exchange(httpMethod = httpMethod, url = targetUrlFor(path = path), headers = headers, body = null)
    }

    fun springEnvironment(): Environment? {
        return environment
    }

    override fun executeRequest(dataTable: DataTable, httpMethod: HttpMethod, authorized: Boolean) {
        calledOverrides += "executeRequest(dataTable)"
        super.executeRequest(dataTable = dataTable, httpMethod = httpMethod, authorized = authorized)
    }

    override fun setDefaultBearerToken(defaultBearerToken: String?) {
        defaultBearerTokenSetDuringInit = defaultBearerToken.orEmpty()
        super.setDefaultBearerToken(defaultBearerToken = defaultBearerToken)
    }

    override fun preparePath(dataTable: DataTable): String {
        calledOverrides += "preparePath"
        return super.preparePath(dataTable = dataTable)
    }

    override fun targetUrlFor(path: String): String {
        calledOverrides += "targetUrlFor"
        return super.targetUrlFor(path = path)
    }

    override fun setLatestResponse(latestResponse: ResponseEntity<String>?) {
        calledOverrides += "setLatestResponse"
        super.setLatestResponse(latestResponse = latestResponse)
    }

    override fun handleRestError(error: Throwable) {
        calledOverrides += "handleRestError"
        super.handleRestError(error = error)
    }
}
