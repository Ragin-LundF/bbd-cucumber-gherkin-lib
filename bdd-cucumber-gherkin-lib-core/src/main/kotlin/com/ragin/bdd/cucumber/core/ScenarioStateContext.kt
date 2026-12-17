package com.ragin.bdd.cucumber.core

import io.cucumber.java.Scenario
import net.javacrumbs.jsonunit.core.Option
import org.springframework.http.ResponseEntity

object ScenarioStateContext {
    var latestResponse: ResponseEntity<String>? = null

    /**
     * The running Cucumber scenario, so that every glue class can report into the Cucumber report.
     *
     * Set by the logging hook at order 1 and therefore available to every step. `null` outside of a
     * Cucumber run, which makes reporting a no-op instead of a failure.
     *
     * Deliberately **not** cleared by [reset]: that runs at order 3, which is after the hook that
     * sets this, so clearing it here would throw away the scenario before the first step and every
     * report would come out empty. Every scenario overwrites it, so no state leaks between them.
     */
    var scenario: Scenario? = null
    var fileBasePath: String = ""
    var urlBasePath: String = ""

    /**
     * Logical name of the service (web server) the next requests are sent to.
     *
     * `null` means that the service is derived from the requested path, which is the default.
     */
    var serviceName: String? = null

    /** Client selected for this scenario; `null` uses `BddProperties.defaultClient`. */
    var clientName: String? = null
    var bearerToken: String? = null
    var editableBody: String? = ""
    var uriPath: String = ""
    var defaultBearerToken: String = ""

    // all four maps are public mutable API: `val` or a read-only type would break consumers
    // (setters and HashMap in the signatures)
    @Suppress("DoubleMutabilityForCollection")
    var headerValues: HashMap<String, String> = hashMapOf()

    @Suppress("DoubleMutabilityForCollection")
    var scenarioContextMap: HashMap<String, String> = hashMapOf()

    @Suppress("DoubleMutabilityForCollection")
    var scenarioContextFileMap: HashMap<String, ByteArray> = hashMapOf()

    @Suppress("DoubleMutabilityForCollection")
    var userTokenMap: HashMap<String, String> = hashMapOf()
    private val jsonPathOptions: MutableList<Option> = mutableListOf()
    var executionTime = -1L
    var dynamicProxyHost: String? = null
    var dynamicProxyPort: Int? = null
    var polling = Polling()

    /**
     * Add IGNORING_EXTRA_ARRAY_ITEMS option to the jsonPathOptions
     */
    fun addJsonIgnoringExtraArrayElements() {
        jsonPathOptions.add(element = Option.IGNORING_EXTRA_ARRAY_ITEMS)
    }

    /**
     * Add IGNORING_EXTRA_FIELDS option to the jsonPathOptions
     */
    fun addJsonIgnoringExtraFields() {
        jsonPathOptions.add(element = Option.IGNORING_EXTRA_FIELDS)
    }

    /**
     * Add IGNORING_ARRAY_ORDER option to the jsonPathOptions
     */
    fun addJsonIgnoringArrayOrder() {
        jsonPathOptions.add(element = Option.IGNORING_ARRAY_ORDER)
    }

    /**
     * Reset states
     */
    fun reset() {
        executionTime = System.currentTimeMillis()
        latestResponse = null
        fileBasePath = ""
        urlBasePath = ""
        serviceName = null
        clientName = null
        editableBody = ""
        headerValues.clear()
        jsonPathOptions.clear()
        bearerToken = defaultBearerToken
        polling.clear()
        scenarioContextFileMap.clear()
    }

    fun resolveEntry(key: String): String {
        return scenarioContextMap[key] ?: key
    }

    fun resolveFileEntry(key: String): ByteArray {
        return requireNotNull(scenarioContextFileMap[key]) { "Entry $key not found in scenario file context" }
    }

    fun getJsonPathOptions(): List<Option> {
        // Defensive copy: handing out the backing list lets callers mutate global state.
        return jsonPathOptions.toList()
    }

    @JvmStatic
    fun current(): ScenarioStateContext {
        return this
    }

    class Polling {
        var pollEverySeconds: Long = 0
        var numberOfPolls: Int = -1

        fun clear() {
            pollEverySeconds = 0
            numberOfPolls = -1
        }
    }
}
