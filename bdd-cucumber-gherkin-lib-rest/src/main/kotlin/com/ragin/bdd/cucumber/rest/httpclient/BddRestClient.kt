package com.ragin.bdd.cucumber.rest.httpclient

import com.ragin.bdd.cucumber.config.BddProperties
import org.springframework.boot.test.http.server.LocalTestWebServer
import org.springframework.context.ApplicationContext
import org.springframework.web.client.RestClient

/**
 * The HTTP client that every REST glue class of the library shares.
 *
 * The library builds its own [RestClient] - the successor of the deprecated `TestRestTemplate` - instead
 * of using an auto-configured client, because the request factory has to be replaced at runtime (proxy
 * step, security scan). Relative paths are resolved against the
 * application under test; without a local web server they stay relative and only absolute URLs work.
 *
 * Registered by `RestClientBeanConfig`. Define your own bean of this type to replace it.
 */
open class BddRestClient(
    private val bddProperties: BddProperties,
    private val applicationContext: ApplicationContext? = null
) {
    @Volatile
    var client: RestClient = build()
        private set

    /**
     * Builds the client again with a new request factory, so that a proxy configured in
     * `ScenarioStateContext` since the last build is used from now on.
     */
    fun rebuild() {
        client = build()
    }

    private fun build(): RestClient {
        val builder = RestClient.builder()
            .requestFactory(ClientHttpRequestFactory(bddProperties = bddProperties).createRequestFactory())
        applicationContext
            ?.let { context -> LocalTestWebServer.get(context) }
            ?.let { localServer -> builder.uriBuilderFactory(localServer.uriBuilderFactory()) }
        return builder.build()
    }
}
