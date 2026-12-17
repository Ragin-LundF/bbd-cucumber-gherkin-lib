package com.ragin.bdd.cucumbertests.client

import com.ragin.bdd.cucumber.config.BddProperties
import com.ragin.bdd.cucumber.rest.httpclient.BddRestClient
import org.springframework.context.ApplicationContext
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient

/**
 * A consumer's own [BddRestClient]: every named client sends its name in [CLIENT_NAME_HEADER], the client
 * `default` sends nothing, so the scenarios that do not select a client run exactly as with the library's bean.
 */
@Component
internal class ClientNameHeaderRestClient(
    bddProperties: BddProperties,
    applicationContext: ApplicationContext
) : BddRestClient(bddProperties = bddProperties, applicationContext = applicationContext) {
    override fun customize(name: String, builder: RestClient.Builder) {
        if (name != BddProperties.DEFAULT_CLIENT) {
            builder.defaultHeader(CLIENT_NAME_HEADER, name)
        }
    }

    companion object {
        const val CLIENT_NAME_HEADER = "X-Client-Name"
    }
}
