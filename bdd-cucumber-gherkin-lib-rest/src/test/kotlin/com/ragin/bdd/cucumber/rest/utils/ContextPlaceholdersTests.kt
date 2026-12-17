package com.ragin.bdd.cucumber.rest.utils

import com.ragin.bdd.cucumber.core.ScenarioStateContext
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

internal class ContextPlaceholdersTests {

    @BeforeTest
    fun setUp() {
        ScenarioStateContext.scenarioContextMap.clear()
        ScenarioStateContext.scenarioContextMap["ID"] = "42"
    }

    @AfterTest
    fun tearDown() {
        ScenarioStateContext.scenarioContextMap.clear()
    }

    @Test
    internal fun `unknown keys, JSON-Unit expressions and defaults stay unchanged while known keys are replaced`() {
        val untouched = $$"""{"a": "${UNKNOWN}", "b": "${json-unit.ignore}", "c": "${UNKNOWN:-x}", """

        assertEquals(
            expected = "$untouched\"d\": 42}",
            actual = replaceContextPlaceholders(text = untouched + $$""""d": ${ID}}""")
        )
    }

    @Test
    internal fun `a dollar before a placeholder is no escape`() {
        assertEquals(
            expected = "price: $42",
            actual = replaceContextPlaceholders(text = $$$"price: $${ID}")
        )
    }

    @Test
    internal fun `a value that contains a placeholder is inserted literally`() {
        ScenarioStateContext.scenarioContextMap["OUTER"] = $$"${ID}"

        assertEquals(
            expected = $$"""{"value": "${ID}"}""",
            actual = replaceContextPlaceholders(text = $$"""{"value": "${OUTER}"}""")
        )
    }
}
