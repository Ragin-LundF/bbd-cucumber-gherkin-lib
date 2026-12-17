package com.ragin.bdd.cucumber.rest.utils

import com.ragin.bdd.cucumber.core.ScenarioStateContext
import org.springframework.http.ResponseEntity
import kotlin.test.assertNotNull

/**
 * Returns the response of the latest request, or fails the step when that request got no response.
 */
internal fun receivedResponse(): ResponseEntity<String> {
    return assertNotNull(
        actual = ScenarioStateContext.latestResponse,
        message = "No response received: the latest request failed without a response, see the log for the cause"
    )
}
