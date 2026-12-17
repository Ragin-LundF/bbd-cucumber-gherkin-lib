package com.ragin.bdd.cucumber.rest.httpclient

import com.ragin.bdd.cucumber.config.BddProperties
import com.ragin.bdd.cucumber.config.BddProperties.Companion.DEFAULT_CLIENT

/**
 * Fails unless [name] is the built-in client `default` or a client configured under `cucumbertest.clients`.
 *
 * @throws IllegalArgumentException listing the known clients.
 */
internal fun BddProperties.requireKnownClient(name: String) {
    require(value = name == DEFAULT_CLIENT || name in clients) {
        val knownNames = (clients.keys + DEFAULT_CLIENT).sorted().joinToString(separator = ", ")
        "Unknown REST client '$name'. Known clients: $knownNames"
    }
}
