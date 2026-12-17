package com.ragin.bdd.cucumber.rest.glue

import com.ragin.bdd.cucumber.config.BddProperties
import com.ragin.bdd.cucumber.core.ScenarioStateContext
import com.ragin.bdd.cucumber.utils.BddJsonUtils
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/**
 * A scenario cannot expect a step to fail, so the unknown client name of the client sentence is covered here.
 */
internal class GivenRESTStateGlueClientTests {
    @BeforeTest
    fun resetBefore() {
        ScenarioStateContext.reset()
    }

    @AfterTest
    fun resetAfter() {
        ScenarioStateContext.reset()
    }

    @Test
    internal fun `an unknown client name fails at the sentence with the known names and keeps the selection`() {
        val glue = createGlue()
        glue.givenThatTheRestClientIsUsed(clientName = "partner")

        val error = assertFailsWith<IllegalArgumentException> {
            glue.givenThatTheRestClientIsUsed(clientName = "missing")
        }

        assertEquals(
            expected = "Unknown REST client 'missing'. Known clients: audit, default, partner",
            actual = error.message
        )
        assertEquals(expected = "partner", actual = ScenarioStateContext.clientName)
    }

    @Test
    internal fun `default clears the choice so the configured default client applies again`() {
        val glue = createGlue(defaultClient = "audit")
        glue.givenThatTheRestClientIsUsed(clientName = "partner")

        glue.givenThatTheRestClientIsUsed(clientName = "default")

        assertNull(actual = ScenarioStateContext.clientName)
    }

    private fun createGlue(defaultClient: String = BddProperties.DEFAULT_CLIENT): GivenRESTStateGlue {
        val properties = BddProperties(
            authorization = null,
            proxy = null,
            server = null,
            ssl = null,
            clients = mapOf("partner" to BddProperties.Client(), "audit" to BddProperties.Client()),
            defaultClient = defaultClient
        )
        return GivenRESTStateGlue(
            jsonUtils = BddJsonUtils(
                jsonMatcher = emptyList(),
                bddCucumberDateTimeFormatter = emptyList(),
                bddProperties = properties
            ),
            bddProperties = properties
        )
    }
}
