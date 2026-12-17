package com.ragin.bdd.cucumbertests.glue

import com.ragin.bdd.cucumber.config.BddProperties
import com.ragin.bdd.cucumber.core.ScenarioStateContext
import com.ragin.bdd.cucumber.rest.glue.BaseRESTExecutionGlue
import com.ragin.bdd.cucumber.rest.httpclient.BddRestClient
import com.ragin.bdd.cucumber.utils.BddJsonUtils
import io.cucumber.java.en.When
import org.springframework.http.HttpMethod

/**
 * Glue as a consumer project writes it: its own sentence on top of [BaseRESTExecutionGlue], using the
 * library's `{httpMethod}` parameter type. Run by a real scenario, it proves that Cucumber and Spring
 * pick up a consumer's glue class together with the library glue, and that own glue can poll through
 * `executePollRequestUntilResponseIsEqual`.
 */
class OwnRestGlue(
    jsonUtils: BddJsonUtils,
    bddProperties: BddProperties,
    restClient: BddRestClient
) : BaseRESTExecutionGlue(
    jsonUtils = jsonUtils,
    bddProperties = bddProperties,
    restClient = restClient
) {
    @When("my own glue executes a {httpMethod} call to {string}")
    fun myOwnGlueExecutesCallTo(httpMethod: HttpMethod, uri: String) {
        ScenarioStateContext.uriPath = uri
        executeRequest(httpMethod = httpMethod, authorized = false)
    }

    @When("my own glue polls a {httpMethod} call to {string} until the response code is {int}")
    fun myOwnGluePollsCallTo(httpMethod: HttpMethod, uri: String, expectedStatusCode: Int) {
        ScenarioStateContext.uriPath = uri
        executePollRequestUntilResponseIsEqual(
            httpMethod = httpMethod,
            authorized = false,
            expectedStatusCode = expectedStatusCode
        )
    }
}
