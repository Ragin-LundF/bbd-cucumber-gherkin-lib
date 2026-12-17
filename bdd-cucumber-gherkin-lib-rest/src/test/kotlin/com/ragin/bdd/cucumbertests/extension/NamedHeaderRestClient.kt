package com.ragin.bdd.cucumbertests.extension

import com.ragin.bdd.cucumber.config.BddProperties
import com.ragin.bdd.cucumber.rest.httpclient.BddRestClient
import org.springframework.context.ApplicationContext
import org.springframework.web.client.RestClient

/**
 * A consumer's own [BddRestClient] whose overrides both add a value to [CUSTOMIZED_BY_HEADER]: `customize(builder)`
 * adds `default-only`, `customize(name, builder)` the client name. The values show which overrides ran, and in
 * which order.
 */
internal class NamedHeaderRestClient(
    bddProperties: BddProperties,
    applicationContext: ApplicationContext? = null
) : BddRestClient(bddProperties = bddProperties, applicationContext = applicationContext) {
    override fun customize(builder: RestClient.Builder) {
        builder.defaultHeaders { headers -> headers.add(CUSTOMIZED_BY_HEADER, "default-only") }
    }

    override fun customize(name: String, builder: RestClient.Builder) {
        builder.defaultHeaders { headers -> headers.add(CUSTOMIZED_BY_HEADER, name) }
    }

    companion object {
        const val CUSTOMIZED_BY_HEADER = "X-Customized-By"
    }
}
