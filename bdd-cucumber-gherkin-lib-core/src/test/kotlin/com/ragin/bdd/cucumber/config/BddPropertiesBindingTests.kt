package com.ragin.bdd.cucumber.config

import org.springframework.boot.context.properties.bind.BindException
import org.springframework.boot.context.properties.bind.Binder
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

internal class BddPropertiesBindingTests {

    @Test
    internal fun `binds clients and default client next to the existing properties`() {
        val properties = bind(
            values = mapOf(
                "cucumbertest.clients.partner.ssl-bundle" to "partner-bundle",
                "cucumbertest.clients.partner.disable-check" to "true",
                "cucumbertest.clients.plain.disable-check" to "false",
                "cucumbertest.clients.inherit.ssl-bundle" to "inherit-bundle",
                "cucumbertest.default-client" to "partner",
                "cucumbertest.server.host" to "example.test",
                "cucumbertest.ssl.disable-check" to "true",
                "cucumbertest.scenario-context.key" to "value",
                "cucumbertest.services.backend.port" to "8081",
                "cucumbertest.logging.headers" to "true"
            )
        )

        assertEquals(
            expected = mapOf(
                "partner" to BddProperties.Client(sslBundle = "partner-bundle", disableCheck = true),
                "plain" to BddProperties.Client(disableCheck = false),
                "inherit" to BddProperties.Client(sslBundle = "inherit-bundle", disableCheck = null)
            ),
            actual = properties.clients
        )
        assertEquals(expected = "partner", actual = properties.defaultClient)
        assertEquals(expected = "example.test", actual = properties.server?.host)
        assertEquals(expected = true, actual = properties.ssl?.disableCheck)
        assertEquals(expected = mapOf("key" to "value"), actual = properties.scenarioContext)
        assertEquals(expected = "8081", actual = properties.services["backend"]?.port)
        assertTrue(actual = properties.logging.headers)
    }

    @Test
    internal fun `without client properties only the default client exists`() {
        val properties = bind(values = mapOf("cucumbertest.server.host" to "example.test"))

        assertTrue(actual = properties.clients.isEmpty())
        assertEquals(expected = "default", actual = properties.defaultClient)
        assertNull(actual = properties.proxy)
    }

    @Test
    internal fun `binds the hostname check switch globally and per client`() {
        val properties = bind(
            values = mapOf(
                "cucumbertest.ssl.disable-hostname-check" to "true",
                "cucumbertest.clients.on.disable-hostname-check" to "true",
                "cucumbertest.clients.off.disable-hostname-check" to "false",
                "cucumbertest.clients.inherit.ssl-bundle" to "bundle"
            )
        )

        assertEquals(
            expected = BddProperties.SSL(disableCheck = false, disableHostnameCheck = true),
            actual = properties.ssl
        )
        assertEquals(expected = true, actual = properties.clients["on"]?.disableHostnameCheck)
        assertEquals(expected = false, actual = properties.clients["off"]?.disableHostnameCheck)
        assertNull(actual = properties.clients["inherit"]?.disableHostnameCheck)
    }

    @Test
    internal fun `the hostname check stays on when only disable-check is set`() {
        val properties = bind(values = mapOf("cucumbertest.ssl.disable-check" to "true"))

        assertEquals(
            expected = BddProperties.SSL(disableCheck = true, disableHostnameCheck = false),
            actual = properties.ssl
        )
    }

    @Test
    internal fun `the SSL constructor of releases before 4_1 keeps the hostname check on`() {
        val ssl = BddProperties.SSL(disableCheck = true)

        assertEquals(expected = BddProperties.SSL(disableCheck = true, disableHostnameCheck = false), actual = ssl)
    }

    @Test
    internal fun `a client named default is rejected at binding`() {
        val error = assertFailsWith<BindException> {
            bind(values = mapOf("cucumbertest.clients.default.ssl-bundle" to "bundle"))
        }

        val cause = assertIs<IllegalArgumentException>(value = error.rootCause())
        assertTrue(actual = cause.message.orEmpty().contains(other = "cucumbertest.clients.default"))
    }

    @Test
    internal fun `a service binds the client it names`() {
        val properties = bind(
            values = mapOf(
                "cucumbertest.clients.partner.disable-check" to "false",
                "cucumbertest.services.backend.client" to "partner",
                "cucumbertest.services.builtin.client" to "default",
                "cucumbertest.services.plain.port" to "8081"
            )
        )

        assertEquals(expected = "partner", actual = properties.services["backend"]?.client)
        assertEquals(expected = "default", actual = properties.services["builtin"]?.client)
        assertNull(actual = properties.services["plain"]?.client)
    }

    @Test
    internal fun `a service that names an unknown client is rejected at binding`() {
        val error = assertFailsWith<BindException> {
            bind(
                values = mapOf(
                    "cucumbertest.clients.partner.disable-check" to "false",
                    "cucumbertest.services.backend.client" to "unknown"
                )
            )
        }

        val cause = assertIs<IllegalArgumentException>(value = error.rootCause())
        assertEquals(
            expected = "cucumbertest.services.backend.client names the unknown REST client 'unknown'. " +
                "Known clients: default, partner",
            actual = cause.message
        )
    }

    @Test
    internal fun `the constructor of releases before 4_1 keeps only the default client`() {
        val properties = BddProperties(
            authorization = null,
            proxy = null,
            server = null,
            ssl = null,
            scenarioContext = emptyMap(),
            services = emptyMap(),
            logging = BddProperties.Logging()
        )

        assertTrue(actual = properties.clients.isEmpty())
        assertEquals(expected = "default", actual = properties.defaultClient)
    }

    private fun bind(values: Map<String, String>): BddProperties {
        return Binder(MapConfigurationPropertySource(values))
            .bind("cucumbertest", BddProperties::class.java)
            .get()
    }

    private fun Throwable.rootCause(): Throwable {
        return generateSequence(seed = this) { it.cause }.last()
    }
}
