package com.ragin.bdd.cucumber.config

import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.boot.context.properties.bind.ConstructorBinding

@ConfigurationProperties(prefix = "cucumbertest")
data class BddProperties @ConstructorBinding constructor(
    val authorization: Authorization?,
    val proxy: Proxy?,
    val server: Server?,
    val ssl: SSL?,
    val scenarioContext: Map<String, String> = hashMapOf(),
    val services: Map<String, Service> = emptyMap(),
    val logging: Logging = Logging(),
    val clients: Map<String, Client> = emptyMap(),
    val defaultClient: String = DEFAULT_CLIENT
) {
    // Keeps the constructor of 4.0 (and its default-argument variant) for already compiled callers.
    constructor(
        authorization: Authorization?,
        proxy: Proxy?,
        server: Server?,
        ssl: SSL?,
        scenarioContext: Map<String, String> = hashMapOf(),
        services: Map<String, Service> = emptyMap(),
        logging: Logging = Logging()
    ) : this(
        authorization = authorization,
        proxy = proxy,
        server = server,
        ssl = ssl,
        scenarioContext = scenarioContext,
        services = services,
        logging = logging,
        clients = emptyMap(),
        defaultClient = DEFAULT_CLIENT
    )

    init {
        require(value = DEFAULT_CLIENT !in clients) {
            "cucumbertest.clients.$DEFAULT_CLIENT is not allowed: the name \"$DEFAULT_CLIENT\" is reserved for the " +
                "built-in client. Choose another name for the client."
        }
        services.forEach { (serviceName, service) ->
            require(value = service.client == null || service.client == DEFAULT_CLIENT || service.client in clients) {
                val knownNames = (clients.keys + DEFAULT_CLIENT).sorted().joinToString(separator = ", ")
                "cucumbertest.services.$serviceName.client names the unknown REST client '${service.client}'. " +
                    "Known clients: $knownNames"
            }
        }
    }

    data class Authorization(val bearerToken: AuthorizationBearer) {
        /**
         * Authorization
         */
        data class AuthorizationBearer(val default: String? = null, val noscope: String? = null,)
    }

    /**
     * Proxy
     */
    data class Proxy(val host: String = "http", val port: Int?)

    /**
     * Server
     */
    data class Server(val protocol: String = "http", val host: String?, val port: String?)

    /**
     * TLS checks of the REST clients. `disableCheck` trusts every certificate (the host name is still checked);
     * `disableHostnameCheck` accepts a certificate that was issued for another host name.
     */
    data class SSL(
        val disableCheck: Boolean = false,
        val disableHostnameCheck: Boolean = false
    ) {
        // Keeps the constructor of 4.0 (and its default-argument variant) for already compiled callers.
        // No @ConstructorBinding here: Spring binds the Kotlin primary constructor, and the annotation would also land
        // on the generated no-args constructor, which Spring rejects.
        constructor(disableCheck: Boolean = false) : this(disableCheck = disableCheck, disableHostnameCheck = false)
    }

    /**
     * Controls what the library reports about a request while a scenario runs.
     *
     * The summary lines (method, URL, status code, duration) are always reported. These switches only
     * decide how much detail is added next to them. Bodies and headers are attached to the Cucumber
     * report, where they are collapsed, so a large payload does not get in the way.
     */
    data class Logging(
        val requestBody: Boolean = true,
        val responseBody: Boolean = true,
        val headers: Boolean = false,
        val sql: Boolean = false,
        val prettyJson: Boolean = true,
        val maxBodyLength: Int = DEFAULT_MAX_BODY_LENGTH
    ) {
        companion object {
            const val DEFAULT_MAX_BODY_LENGTH = 8192
        }
    }

    /**
     * An additional web server of the application under test, addressable by a logical name.
     *
     * Every field is optional. A field that is left out falls back to the value that was discovered
     * from the Spring environment, so a service that only needs a different port can be configured
     * with that single property. Values may contain `${...}` placeholders, which are resolved
     * against the Spring environment when the request is executed and not when the properties are
     * bound. Random ports are only known after the server has started.
     *
     * `basePath` is prepended to every URL of this service. `pathPrefixes` only decides which
     * service a path is routed to and is never added to the URL. An empty `pathPrefixes` list
     * disables the automatic routing that would otherwise apply to this service.
     *
     * `client` names the REST client (`default` or a key of `cucumbertest.clients`) for requests to this
     * service. The sentence `Given that the REST client {string} is used` takes precedence over it;
     * `null` uses `cucumbertest.default-client`. An unknown name fails at startup.
     */
    data class Service(
        val protocol: String? = null,
        val host: String? = null,
        val port: String? = null,
        val basePath: String? = null,
        val pathPrefixes: List<String>? = null,
        val client: String? = null
    ) {
        // Keeps the constructor of 4.0 (and its default-argument variant) for already compiled callers.
        // No @ConstructorBinding here, see SSL.
        constructor(
            protocol: String? = null,
            host: String? = null,
            port: String? = null,
            basePath: String? = null,
            pathPrefixes: List<String>? = null
        ) : this(
            protocol = protocol,
            host = host,
            port = port,
            basePath = basePath,
            pathPrefixes = pathPrefixes,
            client = null
        )
    }

    /**
     * An additional named REST client, built on first use. `sslBundle` names a Spring Boot SSL bundle
     * (`spring.ssl.bundle.*`) for this client; it must exist when the client is first used.
     *
     * `disableCheck`: `true` trusts every certificate; ignored with `sslBundle`, whose trust material decides.
     * `disableHostnameCheck`: `true` accepts a certificate issued for another host name, with or without
     * `sslBundle`. `null` uses the global `cucumbertest.ssl.disable-check` or
     * `cucumbertest.ssl.disable-hostname-check`.
     */
    data class Client(
        val sslBundle: String? = null,
        val disableCheck: Boolean? = null,
        val disableHostnameCheck: Boolean? = null
    )

    companion object {
        /** Name of the built-in client; reserved, so it cannot be configured under `cucumbertest.clients`. */
        const val DEFAULT_CLIENT = "default"
    }
}
