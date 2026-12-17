package com.ragin.bdd.cucumbertests.extension

import com.ragin.bdd.cucumber.config.BddProperties
import com.ragin.bdd.cucumber.rest.httpclient.BddRestClient
import org.springframework.web.client.RestClient

/**
 * A consumer's own [BddRestClient], configured from its own constructor property like an mTLS setup
 * that needs an injected SSL bundle.
 */
internal class HeaderRestClient(
    bddProperties: BddProperties,
    private val headerValue: String
) : BddRestClient(bddProperties = bddProperties) {
    override fun customize(builder: RestClient.Builder) {
        builder.defaultHeader(HEADER_NAME, headerValue)
    }

    companion object {
        const val HEADER_NAME = "X-Consumer-Setup"
    }
}
