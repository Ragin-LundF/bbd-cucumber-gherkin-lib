package com.ragin.bdd.cucumber.rest.httpclient

import com.ragin.bdd.cucumber.config.BddProperties
import com.ragin.bdd.cucumber.core.ScenarioStateContext
import javax.net.ssl.SSLContext
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient
import org.apache.hc.client5.http.impl.classic.HttpClientBuilder
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder
import org.apache.hc.client5.http.ssl.ClientTlsStrategyBuilder
import org.apache.hc.client5.http.ssl.HostnameVerificationPolicy
import org.apache.hc.client5.http.ssl.NoopHostnameVerifier
import org.apache.hc.client5.http.ssl.TlsSocketStrategy
import org.apache.hc.client5.http.ssl.TrustAllStrategy
import org.apache.hc.core5.http.HttpHost
import org.apache.hc.core5.ssl.SSLContexts
import org.springframework.http.client.ClientHttpRequestFactory
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory
import java.net.Proxy

/**
 * Builds the Apache HttpClient based request factory of a REST client.
 *
 * @param sslContext TLS context of the client, e.g. from a Spring `SslBundle` (`bundle.createSslContext()`).
 *        `null` keeps the JVM default, or trust-all when [disableCheck] is set. Only the context is used:
 *        bundle options such as enabled protocols and ciphers are not applied.
 * @param disableCheck without an [sslContext], trusts every certificate; the JVM still checks the host name.
 *        Ignored for trust when an [sslContext] is given. Defaults to the global `cucumbertest.ssl.disable-check`.
 * @param disableHostnameCheck accepts a certificate issued for another host name, with or without an
 *        [sslContext]. Defaults to the global `cucumbertest.ssl.disable-hostname-check`.
 */
open class ClientHttpRequestFactory @JvmOverloads constructor(
    private val bddProperties: BddProperties,
    private val sslContext: SSLContext? = null,
    private val disableCheck: Boolean = bddProperties.ssl?.disableCheck == true,
    private val disableHostnameCheck: Boolean = bddProperties.ssl?.disableHostnameCheck == true,
) {
    fun createRequestFactory(): ClientHttpRequestFactory {
        return HttpComponentsClientHttpRequestFactory(
            createHttpClient()
        )
    }

    protected fun createHttpClient(proxyHost: String? = null, proxyPort: Int? = null): CloseableHttpClient {
        val httpClientBuilder = HttpClientBuilder.create()
        httpClientBuilder.disableRedirectHandling()

        val clientSslContext = sslContext ?: replacementContextOrNull()
        if (clientSslContext != null) {
            val tlsStrategyBuilder = ClientTlsStrategyBuilder.create().setSslContext(clientSslContext)
            if (disableCheck || disableHostnameCheck) {
                tlsStrategyBuilder.setHostnameVerifier(NoopHostnameVerifier.INSTANCE)
            }
            if (disableHostnameCheck) {
                // CLIENT only: the default policy also lets JSSE check the host name during the handshake.
                tlsStrategyBuilder.setHostVerificationPolicy(HostnameVerificationPolicy.CLIENT)
            }
            val connectionManager = PoolingHttpClientConnectionManagerBuilder.create()
                .setTlsSocketStrategy(tlsStrategyBuilder.buildClassic() as TlsSocketStrategy)
                .build()
            httpClientBuilder.setConnectionManager(connectionManager)
        }

        var proxyHostUsed: String? = null
        var proxyPortUsed: Int? = null
        if (hasProxyConfigured()) {
            proxyHostUsed = bddProperties.proxy!!.host
            proxyPortUsed = bddProperties.proxy!!.port
        }

        if (proxyHost != null && proxyPort != null) {
            proxyHostUsed = proxyHost
            proxyPortUsed = proxyPort
        }

        val proxy = proxyOrNull(proxyHost = proxyHostUsed, proxyPort = proxyPortUsed)
        if (proxy != null) {
            httpClientBuilder.setProxy(
                HttpHost(
                    Proxy.Type.HTTP.name,
                    proxy.first,
                    proxy.second,
                )
            )
        }
        return httpClientBuilder.build()
    }

    /** Context to use without a given one; `null` keeps the HttpClient default untouched. */
    private fun replacementContextOrNull(): SSLContext? {
        return when {
            disableCheck -> SSLContexts.custom().loadTrustMaterial(null, TrustAllStrategy.INSTANCE).build()
            // Same context the HttpClient would create by default, only the host name check differs.
            disableHostnameCheck -> SSLContexts.createDefault()
            else -> null
        }
    }

    private fun proxyOrNull(proxyHost: String?, proxyPort: Int?): Pair<String, Int>? {
        return if (ScenarioStateContext.dynamicProxyHost != null && ScenarioStateContext.dynamicProxyPort != null) {
            Pair(first = ScenarioStateContext.dynamicProxyHost!!, second = ScenarioStateContext.dynamicProxyPort!!)
        } else if (proxyHost != null && proxyPort != null) {
            Pair(first = proxyHost, second = proxyPort)
        } else {
            null
        }
    }

    private fun hasProxyConfigured(): Boolean {
        return bddProperties.proxy != null &&
            bddProperties.proxy!!.host.isNotEmpty() &&
            bddProperties.proxy!!.port != null && bddProperties.proxy!!.port!! > 0
    }
}
