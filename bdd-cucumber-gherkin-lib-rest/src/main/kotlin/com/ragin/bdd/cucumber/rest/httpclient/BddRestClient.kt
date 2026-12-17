package com.ragin.bdd.cucumber.rest.httpclient

import com.ragin.bdd.cucumber.config.BddProperties
import com.ragin.bdd.cucumber.config.BddProperties.Companion.DEFAULT_CLIENT
import com.ragin.bdd.cucumber.core.ScenarioStateContext
import javax.net.ssl.SSLContext
import org.springframework.boot.ssl.SslBundles
import org.springframework.boot.test.http.server.LocalTestWebServer
import org.springframework.context.ApplicationContext
import org.springframework.web.client.RestClient

/**
 * The HTTP clients that every REST glue class of the library shares.
 *
 * The library builds its own [RestClient]s - the successor of the deprecated `TestRestTemplate` - instead
 * of using an auto-configured client, because the request factory has to be replaced at runtime (proxy
 * step, security scan). Relative paths are resolved against the
 * application under test; without a local web server they stay relative and only absolute URLs work.
 *
 * Besides the built-in client `default`, every client named under `cucumbertest.clients.<name>` exists.
 * Each one is built on first use and then reused. The sentence `Given that the REST client {string} is used`
 * selects one for the rest of the scenario.
 *
 * Registered by `RestClientBeanConfig`. Define your own bean of this type to replace it, for example a
 * subclass that overrides [customize].
 */
open class BddRestClient(
    private val bddProperties: BddProperties,
    private val applicationContext: ApplicationContext? = null
) {
    // Copy-on-write snapshot: the getter reads it without a lock, all writes happen under the lock.
    @Volatile
    private var builtClients: Map<String, RestClient> = emptyMap()
    private var builtForProxy: Pair<String?, Int?>? = null

    /**
     * The client the target service of the current library request names (`cucumbertest.services.<name>.client`).
     * Valid only inside one library request; scenarios run one at a time.
     */
    internal var serviceClientName: String? = null

    /**
     * The selected client: the one of `ScenarioStateContext.clientName`, else the one the target service of the
     * current request names, else `cucumbertest.default-client`.
     *
     * Built on first use and not in the constructor, so that [customize] of a subclass can already
     * use the subclass's own properties.
     *
     * @throws IllegalArgumentException if the selected name is not a known client.
     * @throws IllegalStateException if the selected client uses an SSL bundle but no `SslBundles` bean exists.
     * @throws org.springframework.boot.ssl.NoSuchSslBundleException if the selected client's SSL bundle is unknown.
     */
    val client: RestClient
        get() {
            val name = selectedClientName()
            return builtClients[name] ?: buildIfNeeded(name = name)
        }

    /**
     * Drops all built clients if the proxy in `ScenarioStateContext` changed since they were built, so that
     * each one uses the proxy from its next use on. Otherwise the clients are kept.
     */
    @Synchronized
    fun rebuild() {
        dropClientsIfProxyChanged()
    }

    /**
     * Configures the client `default`, right before it is built. Does nothing by default. Called before
     * `customize(name, builder)`; use that one to configure the other clients too.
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
     * security scan proxy and the `cucumbertest.ssl.*` checks.
     */
    protected open fun customize(builder: RestClient.Builder) {
        // no customization by default
    }

    /**
     * Configures every client, including `default`, right before it is built. Does nothing by default.
     *
     * Only known clients are built: a client that is set up here alone must still be declared with at least
     * one property, for example `cucumbertest.clients.partner.disable-check: false`.
     * As with `customize(builder)`, a request factory set here replaces the one of the library.
     */
    protected open fun customize(name: String, builder: RestClient.Builder) {
        // no customization by default
    }

    private fun selectedClientName(): String {
        return ScenarioStateContext.clientName ?: serviceClientName ?: bddProperties.defaultClient
    }

    @Synchronized
    private fun buildIfNeeded(name: String): RestClient {
        dropClientsIfProxyChanged()
        builtClients[name]?.let { return it }
        val newClient = build(name = name)
        builtClients = builtClients + (name to newClient)
        return newClient
    }

    private fun dropClientsIfProxyChanged() {
        // The bound BddProperties never change, so the dynamic proxy is the only input that can.
        val proxy = Pair(first = ScenarioStateContext.dynamicProxyHost, second = ScenarioStateContext.dynamicProxyPort)
        if (proxy != builtForProxy) {
            builtClients = emptyMap()
            builtForProxy = proxy
        }
    }

    private fun build(name: String): RestClient {
        val builder = RestClient.builder().requestFactory(requestFactoryFor(name = name).createRequestFactory())
        applicationContext
            ?.let { context -> LocalTestWebServer.get(context) }
            ?.let { localServer -> builder.uriBuilderFactory(localServer.uriBuilderFactory()) }
        if (name == DEFAULT_CLIENT) {
            customize(builder = builder)
        }
        customize(name = name, builder = builder)
        return builder.build()
    }

    private fun requestFactoryFor(name: String): ClientHttpRequestFactory {
        if (name == DEFAULT_CLIENT) {
            return ClientHttpRequestFactory(bddProperties = bddProperties)
        }
        bddProperties.requireKnownClient(name = name)
        val settings = bddProperties.clients.getValue(name)
        return ClientHttpRequestFactory(
            bddProperties = bddProperties,
            sslContext = settings.sslBundle?.let { bundleName -> sslContextOf(bundleName = bundleName, name = name) },
            disableCheck = settings.disableCheck ?: (bddProperties.ssl?.disableCheck == true),
            disableHostnameCheck = settings.disableHostnameCheck ?: (bddProperties.ssl?.disableHostnameCheck == true)
        )
    }

    private fun sslContextOf(bundleName: String, name: String): SSLContext {
        val sslBundles = applicationContext?.getBeanProvider(SslBundles::class.java)?.ifAvailable
        checkNotNull(value = sslBundles) {
            "REST client '$name' uses the SSL bundle '$bundleName', but no SslBundles bean is available. " +
                "Define the bundle under spring.ssl.bundle.*."
        }
        return sslBundles.getBundle(bundleName).createSslContext()
    }
}
