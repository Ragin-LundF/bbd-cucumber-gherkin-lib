package com.ragin.bdd.cucumber.rest.utils

import com.ragin.bdd.cucumber.core.ScenarioStateContext
import org.apache.commons.text.StringSubstitutor

private const val PLACEHOLDER_PREFIX = $$"${"
// StringSubstitutor always has an escape char; NUL never occurs in JSON or XML text, so it never triggers.
private const val UNUSED_ESCAPE_CHAR = 0.toChar()

// Plain text replacement for bodies: no recursion into values, no `$${` escape and no `${key:-default}`,
// so that every text other than `${known-key}` (for example `${json-unit.ignore}`) stays as it is.
private val bodySubstitutor = StringSubstitutor { key -> ScenarioStateContext.scenarioContextMap[key] }
    .setDisableSubstitutionInValues(true)
    .setEscapeChar(UNUSED_ESCAPE_CHAR)
    .setValueDelimiterMatcher(null)

/**
 * Replaces every `${key}` in [text] whose key is in the scenario context with its value; other text is unchanged.
 */
internal fun replaceContextPlaceholders(text: String): String {
    if (!text.contains(PLACEHOLDER_PREFIX)) {
        return text
    }
    return bodySubstitutor.replace(text)
}
