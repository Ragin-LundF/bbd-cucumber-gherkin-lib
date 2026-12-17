package com.ragin.bdd.cucumbertests.library.test

import com.ragin.bdd.cucumbertests.client.ClientNameHeaderRestClient.Companion.CLIENT_NAME_HEADER
import com.ragin.bdd.cucumbertests.extensions.toJsonString
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RestController

/**
 * Echoes which REST client sent the request: the client name header, or `none` without it.
 */
@RestController
class ClientNameCheck {
    @GetMapping("/api/v1/client")
    fun echoClientName(
        @RequestHeader(CLIENT_NAME_HEADER, required = false) clientName: String?
    ): ResponseEntity<String> {
        return ResponseEntity.ok(mapOf("client" to (clientName ?: "none")).toJsonString())
    }
}
