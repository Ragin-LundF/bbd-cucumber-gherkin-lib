package com.ragin.bdd.cucumber.rest.httpclient

import com.ragin.bdd.cucumber.config.BddProperties
import com.ragin.bdd.cucumber.core.ScenarioStateContext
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
 * Registered by `RestClientBeanConfig`. Define your own bean of this type to replace it, for example a
 * subclass that overrides [customize].
 */
open class BddRestClient(
    private val bddProperties: BddProperties,
    private val applicationContext: ApplicationContext? = null
) {
    @Volatile
    private var builtClient: RestClient? = null
    private var builtForProxy: Pair<String?, Int?>? = null

    /**
     * Built on first use and not in the constructor, so that [customize] of a subclass can already
     * use the subclass's own properties.
     */
    val client: RestClient
        get() {
            return builtClient ?: buildIfNeeded()
        }

    /**
     * Builds the client again with a new request factory if the proxy in `ScenarioStateContext` changed
     * since the last build, so that the proxy is used from now on. Otherwise the client is kept.
     */
    fun rebuild() {
        buildIfNeeded()
    }

    /**
     * Configures every client this class builds, right before it is built. Does nothing by default.
     *
     * Override it to set up what the library does not, for example mutual TLS with a Spring SSL bundle:
     *
     * ```kotlin
     * @Component
     * class MtlsRestClient(
     *     bddProperties: BddProperties,
     *     applicationContext: ApplicationContext,
     *     private val sslBundles: SslBundles
     * ) : BddRestClient(bddProperties = bddProperties, applicationContext = applicationContext) {
     *     override fun customize(builder: RestClient.Builder) {
     *         val settings = HttpClientSettings.ofSslBundle(sslBundles.getBundle("client"))
     *             .withRedirects(HttpRedirects.DONT_FOLLOW)
     *         builder.requestFactory(ClientHttpRequestFactoryBuilder.httpComponents().build(settings))
     *     }
     * }
     * ```
     *
     * A request factory set here replaces the one of the library, and with it the proxy sentence, the
     * security scan proxy and `cucumbertest.ssl.disableCheck`.
     */
    protected open fun customize(builder: RestClient.Builder) {
        // no customization by default
    }

    @Synchronized
    private fun buildIfNeeded(): RestClient {
        // The bound BddProperties never change, so the dynamic proxy is the only input that can.
        val proxy = Pair(first = ScenarioStateContext.dynamicProxyHost, second = ScenarioStateContext.dynamicProxyPort)
        val current = builtClient
        if (current != null && proxy == builtForProxy) {
            return current
        }
        val newClient = build()
        builtForProxy = proxy
        builtClient = newClient
        return newClient
    }

    private fun build(): RestClient {
        val builder = RestClient.builder()
            .requestFactory(ClientHttpRequestFactory(bddProperties = bddProperties).createRequestFactory())
        applicationContext
            ?.let { context -> LocalTestWebServer.get(context) }
            ?.let { localServer -> builder.uriBuilderFactory(localServer.uriBuilderFactory()) }
        customize(builder = builder)
        return builder.build()
    }
}
