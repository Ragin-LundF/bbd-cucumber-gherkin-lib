package com.ragin.bdd.cucumber.core

import com.ragin.bdd.cucumber.config.BddProperties
import com.ragin.bdd.cucumber.utils.BddJsonUtils
import com.ragin.bdd.cucumbertests.extension.ExtensionCoreGlue
import java.nio.charset.StandardCharsets
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Safety net for consumer glue built on [BaseCucumberCore]: drives [ExtensionCoreGlue] with the real
 * collaborators, without Spring or Cucumber.
 */
internal class BaseCucumberCoreExtensionTests {
    @BeforeTest
    fun resetBefore() {
        ScenarioStateContext.reset()
    }

    @AfterTest
    fun resetAfter() {
        ScenarioStateContext.reset()
    }

    @Test
    internal fun `file helpers resolve the path through the getFilePath override`() {
        val glue = createGlue()

        val text = glue.readText(path = "fixtures:payload.json")
        val bytes = glue.readBytes(path = "fixtures:payload.json")

        assertEquals(expected = text, actual = bytes.toString(charset = StandardCharsets.UTF_8))
        glue.assertSameJson(expected = text, actual = """{"count":2,"name":"Alpha"}""")
        glue.assertSameJsonWithoutOptions(expected = text, actual = """{"name":"Alpha","count":2}""")
    }

    @Test
    internal fun `helpers that depend on the scenario or properties work outside a Cucumber run`() {
        val glue = createGlue()

        glue.report(line = "outside a scenario")

        assertNull(actual = glue.configuredServerHost())
    }

    private fun createGlue(): ExtensionCoreGlue {
        val properties = BddProperties(authorization = null, proxy = null, server = null, ssl = null)
        return ExtensionCoreGlue(
            jsonUtils = BddJsonUtils(
                jsonMatcher = emptyList(),
                bddCucumberDateTimeFormatter = emptyList(),
                bddProperties = properties
            ),
            bddProperties = properties
        )
    }
}
