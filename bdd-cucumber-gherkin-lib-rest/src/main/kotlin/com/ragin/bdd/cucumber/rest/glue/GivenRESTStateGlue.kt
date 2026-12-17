package com.ragin.bdd.cucumber.rest.glue

import com.ragin.bdd.cucumber.config.BddProperties
import com.ragin.bdd.cucumber.core.BaseCucumberCore
import com.ragin.bdd.cucumber.core.ScenarioStateContext
import com.ragin.bdd.cucumber.rest.extensions.asNonNullMap
import com.ragin.bdd.cucumber.rest.httpclient.requireKnownClient
import com.ragin.bdd.cucumber.utils.BddJsonUtils
import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Given
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * This class contains steps to edit the test state.
 */
// every public function is a step definition of the public API; splitting the class would break the public API
@Suppress("TooManyFunctions")
class GivenRESTStateGlue(jsonUtils: BddJsonUtils, bddProperties: BddProperties) :
    BaseCucumberCore(
        jsonUtils = jsonUtils,
        bddProperties = bddProperties
    ) {
    /**
     * Defines the base path to which other paths are relative
     *
     * @param basePath of files
     */
    @Given("that all file paths are relative to {string}")
    fun givenThatAllFilePathsAreRelativeTo(basePath: String) {
        ScenarioStateContext.fileBasePath = basePath
    }

    /**
     * Defines the base URL path to which other URLs are relative
     *
     * @param basePath  of the URLs
     */
    @Given("that all URLs are relative to {string}")
    fun givenThatAllURLsAreRelativeTo(basePath: String) {
        ScenarioStateContext.urlBasePath = basePath
    }

    /**
     * Defines the service (web server) that the following requests are sent to.
     *
     * The service names are the namespaces Spring Boot uses for the web servers it starts
     * (`server` for the application itself, `management` for the actuator port) plus every name
     * configured under `cucumbertest.services`. Use `server` to switch back to the default.
     *
     * @param serviceName   name of the service, or a scenario context key holding it
     */
    @Given("that the service {string} is used")
    fun givenThatTheServiceIsUsed(serviceName: String) {
        ScenarioStateContext.serviceName = ScenarioStateContext.resolveEntry(key = serviceName)
    }

    /**
     * Defines the REST client that the following requests of this scenario are sent with.
     *
     * The client names are `default` (the built-in client) plus every name configured under
     * `cucumbertest.clients`. `default` clears the choice: the following requests use the automatic choice again
     * (`cucumbertest.default-client`), as at the start of every scenario.
     *
     * @param clientName    name of the client, or a scenario context key holding it
     * @throws IllegalArgumentException if the name is not a known client; the message lists the known ones.
     */
    @Given("that the REST client {string} is used")
    fun givenThatTheRestClientIsUsed(clientName: String) {
        val resolvedName = ScenarioStateContext.resolveEntry(key = clientName)
        bddProperties.requireKnownClient(name = resolvedName)
        ScenarioStateContext.clientName = resolvedName.takeUnless { it == BddProperties.DEFAULT_CLIENT }
    }

    /**
     * Set a list of users and tokens.
     *
     * @param userDataTable     data table which contains the user in the first row and token in the second
     */
    @Given("that the following users and tokens are existing")
    fun givenThatUsersAndTokensExisting(userDataTable: DataTable) {
        userDataTable.asNonNullMap().forEach { (user, token) ->
            ScenarioStateContext.userTokenMap[user] = ScenarioStateContext.resolveEntry(key = token)
        }
    }

    /**
     * Defines to use a bearer token without scopes
     *
     * @param user name of the user
     */
    @Given("that the user is {string}")
    fun givenThatTheUserIs(user: String) {
        ScenarioStateContext.bearerToken = ScenarioStateContext
            .userTokenMap[ScenarioStateContext.resolveEntry(key = user)]
    }

    /**
     * Defines to use a bearer token without scopes
     */
    @Given("that a bearer token without scopes is used")
    fun givenThatBearerTokenWithoutScopesIsUsed() {
        ScenarioStateContext.bearerToken = bddProperties.authorization?.bearerToken?.noscope
    }

    /**
     * Define to use a API path for a concrete endpoint
     *
     * @param apiPath   path of the endpoint
     */
    @Given("that the API path is {string}")
    fun givenThatAPIPathIs(apiPath: String) {
        ScenarioStateContext.uriPath = apiPath
    }

    /**
     * Define to use a file as the body
     *
     * @param pathToFile path to file for body
     * @throws IOException error while reading file
     */
    @Given("that the file {string} is used as the body")
    @Throws(IOException::class)
    fun givenThatTheFileIsUsedAsTheBody(pathToFile: String) {
        ScenarioStateContext.editableBody = readFileAsString(path = pathToFile)
    }

    /**
     * Define to use a body directly
     *
     * @param body of the next request
     */
    @Given("^that the body of the request is$")
    fun givenThatTheBodyOfRequestIs(body: String) {
        ScenarioStateContext.editableBody = body
    }

    /**
     * Offers the possibility to set static values to the context
     *
     * @param key       Key in the context map
     * @param value     Value that should be used
     */
    @Given("that the context contains the key {string} with the value {string}")
    fun givenThatContextContainsKeyValue(key: String, value: String) {
        ScenarioStateContext.scenarioContextMap[key] = value
    }

    /**
     * With this sentence it is possible to add static values to the context map.
     *
     *
     *
     * DataTable looks like:
     * <pre>
     * | key | value |
     * | resourceId    | abc-def-gh |
     * | subResourceId | zyx-wvu-ts |
     </pre> *
     *
     * @param dataTable  DataTable with the key "key" and value "value"
     */
    @Given("that the context contains the following 'key' and 'value' pairs")
    fun givenThatContextContainsKeyValuePairFromDataTable(dataTable: DataTable) {
        ScenarioStateContext.scenarioContextMap.putAll(dataTable.asNonNullMap())
    }

    /**
     * Configure the JSON assertion, that arrays can contain more elements than the expected JSON has
     */
    @Given("that the response JSON can contain arrays with extra elements")
    fun givenThatJsonCanContainExtraArrayElements() {
        ScenarioStateContext.addJsonIgnoringExtraArrayElements()
    }

    /**
     * Configure the JSON assertion, that arrays can contain more fields than the expected JSON has
     */
    @Given("that the response JSON can contain extra fields")
    fun givenThatJsonCanContainExtraFields() {
        ScenarioStateContext.addJsonIgnoringExtraFields()
    }

    /**
     * Configure the JSON assertion, that arrays have a different order than the expected JSON has
     */
    @Given("that the response JSON can contain arrays in different order")
    fun givenThatJsonHasDifferentArrayOrders() {
        ScenarioStateContext.addJsonIgnoringArrayOrder()
    }

    @Given("that the stored data in the scenario context map has been reset")
    fun givenThatStoredDataInContextMapHasBeenReset() {
        ScenarioStateContext.scenarioContextMap = HashMap()
    }

    @Given("that the request body in the scenario context map has been reset")
    fun givenThatStoredRequestBodyInContextMapHasBeenReset() {
        ScenarioStateContext.editableBody = ""
    }

    @Given("that the Bearer token is {string}")
    fun givenThatBearerTokenIsUsed(bearerToken: String) {
        ScenarioStateContext.bearerToken = ScenarioStateContext.resolveEntry(key = bearerToken)
    }

    @Given("that a requests polls every {int} seconds")
    fun givenPollingSeconds(seconds: Long) {
        ScenarioStateContext.polling.pollEverySeconds = seconds
    }

    @Given("that a requests polls for {int} times")
    fun givenPollingNumberOfPolls(numberOfPolls: Int) {
        ScenarioStateContext.polling.numberOfPolls = numberOfPolls
    }

    @Given("that a request polls every {int} seconds for {int} times")
    fun givenPollingSecondsAndNumberOfPolls(seconds: Long, numberOfPolls: Int) {
        ScenarioStateContext.polling.pollEverySeconds = seconds
        ScenarioStateContext.polling.numberOfPolls = numberOfPolls
    }

    @Given("that a date {int} days in the past is stored as {string}")
    fun givenDateDaysInPastStoredInContext(daysInPast: Long, contextKey: String) {
        storeDate(contextKey = contextKey, date = LocalDate.now().minusDays(daysInPast))
    }

    @Given("that a date {int} months in the past is stored as {string}")
    fun givenDateMonthsInPastStoredInContext(daysInPast: Long, contextKey: String) {
        storeDate(contextKey = contextKey, date = LocalDate.now().minusMonths(daysInPast))
    }

    @Given("that a date {int} years in the past is stored as {string}")
    fun givenDateYearsInPastStoredInContext(daysInPast: Long, contextKey: String) {
        storeDate(contextKey = contextKey, date = LocalDate.now().minusYears(daysInPast))
    }

    @Given("that a date {int} days in the future is stored as {string}")
    fun givenDateDaysInFutureStoredInContext(daysInFuture: Long, contextKey: String) {
        storeDate(contextKey = contextKey, date = LocalDate.now().plusDays(daysInFuture))
    }

    @Given("that a date {int} months in the future is stored as {string}")
    fun givenDateMonthsInFutureStoredInContext(daysInFuture: Long, contextKey: String) {
        storeDate(contextKey = contextKey, date = LocalDate.now().plusMonths(daysInFuture))
    }

    @Given("that a date {int} years in the future is stored as {string}")
    fun givenDateYearsInFutureStoredInContext(daysInFuture: Long, contextKey: String) {
        storeDate(contextKey = contextKey, date = LocalDate.now().plusYears(daysInFuture))
    }

    @Given("that the file {string} is stored as {string}")
    fun givenFileStoredInContext(filePath: String, contextKey: String) {
        val file = readFileAsByteArray(path = filePath)
        ScenarioStateContext.scenarioContextFileMap[contextKey] = file
        ScenarioStateContext.scenarioContextMap[contextKey] = File(filePath).name
    }

    private fun storeDate(contextKey: String, date: LocalDate) {
        ScenarioStateContext.scenarioContextMap[contextKey] = date.format(DateTimeFormatter.ISO_LOCAL_DATE)
    }
}
