package com.ragin.bdd.cucumber.security.hooks

import com.ragin.bdd.cucumber.config.BddProperties
import com.ragin.bdd.cucumber.core.ScenarioStateContext
import com.ragin.bdd.cucumber.rest.httpclient.BddRestClient
import com.ragin.bdd.cucumber.security.SecurityScanSession
import com.ragin.bdd.cucumber.security.SecurityScanner
import com.ragin.bdd.cucumber.security.config.SecurityScanProperties
import com.ragin.bdd.cucumber.security.config.TargetProperties
import com.ragin.bdd.cucumber.security.models.ProxyEndpoint
import com.ragin.bdd.cucumber.security.models.SecurityAlert
import com.sun.net.httpserver.HttpServer
import org.springframework.core.env.StandardEnvironment
import java.net.InetSocketAddress
import java.nio.file.Path
import java.time.Duration
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The scan only sees traffic that goes through its proxy, so every REST client of the library has to
 * use it - also a named client that a scenario built before the scanner was started.
 *
 * Two JDK `HttpServer`s stand in for the target and the scanner's proxy. A proxy receives the absolute
 * URI in the request line, the target only the path, so each request shows which way it went.
 */
internal class SecurityScanHooksTests {
    private val proxyServer = HttpServer.create(InetSocketAddress("localhost", 0), 0)
    private val targetServer = HttpServer.create(InetSocketAddress("localhost", 0), 0)
    private val proxiedRequests = CopyOnWriteArrayList<String>()
    private val targetRequests = CopyOnWriteArrayList<String>()
    private var previousProxyHost: String? = null
    private var previousProxyPort: Int? = null
    private var previousClientName: String? = null

    @BeforeTest
    fun startServers() {
        previousProxyHost = ScenarioStateContext.dynamicProxyHost
        previousProxyPort = ScenarioStateContext.dynamicProxyPort
        previousClientName = ScenarioStateContext.clientName
        ScenarioStateContext.dynamicProxyHost = null
        ScenarioStateContext.dynamicProxyPort = null
        startRecording(server = proxyServer, requests = proxiedRequests)
        startRecording(server = targetServer, requests = targetRequests)
    }

    @AfterTest
    fun stopServers() {
        proxyServer.stop(0)
        targetServer.stop(0)
        ScenarioStateContext.dynamicProxyHost = previousProxyHost
        ScenarioStateContext.dynamicProxyPort = previousProxyPort
        ScenarioStateContext.clientName = previousClientName
    }

    @Test
    internal fun `a named client built before the scan starts goes through the scan proxy afterwards`() {
        val restClient = BddRestClient(
            bddProperties = BddProperties(
                authorization = null,
                proxy = null,
                server = null,
                ssl = null,
                clients = mapOf(PARTNER to BddProperties.Client())
            )
        )
        ScenarioStateContext.clientName = PARTNER
        requestTarget(restClient = restClient)

        assertEquals(expected = listOf(TARGET_PATH), actual = targetRequests.toList())
        assertEquals(expected = emptyList(), actual = proxiedRequests.toList())

        hooksFor(restClient = restClient).startScannerAndConfigureProxy()
        val status = requestTarget(restClient = restClient)

        assertEquals(expected = NO_CONTENT, actual = status)
        assertEquals(expected = listOf(targetUrl()), actual = proxiedRequests.toList())
        assertEquals(expected = listOf(TARGET_PATH), actual = targetRequests.toList())
    }

    private fun startRecording(server: HttpServer, requests: MutableList<String>) {
        server.createContext("/") { exchange ->
            requests += exchange.requestURI.toString()
            exchange.sendResponseHeaders(NO_CONTENT, -1)
            exchange.close()
        }
        server.start()
    }

    private fun targetUrl(): String {
        return "http://localhost:${targetServer.address.port}$TARGET_PATH"
    }

    private fun requestTarget(restClient: BddRestClient): Int {
        return restClient.client.get().uri(targetUrl()).retrieve().toBodilessEntity().statusCode.value()
    }

    private fun hooksFor(restClient: BddRestClient): SecurityScanHooks {
        val properties = SecurityScanProperties(enabled = true, target = TargetProperties(port = TARGET_PORT))
        val scanner = scannerWithProxy(proxy = ProxyEndpoint(host = "localhost", port = proxyServer.address.port))
        return SecurityScanHooks(
            properties = properties,
            scanner = scanner,
            session = SecurityScanSession(properties = properties, scanner = scanner),
            restClient = restClient,
            environment = StandardEnvironment()
        )
    }

    private fun scannerWithProxy(proxy: ProxyEndpoint): SecurityScanner {
        return object : SecurityScanner {
            override val isRunning: Boolean = false

            override val proxy: ProxyEndpoint = proxy

            override fun start(exposedHostPorts: Set<Int>) {
                // nothing to start
            }

            override fun stop() {
                // nothing to stop
            }

            override fun importRecording() {
                // nothing to import
            }

            override fun importApiDefinition(url: String) {
                // nothing to import
            }

            override fun scan(target: String, budget: Duration, pollInterval: Duration) {
                // nothing to scan
            }

            override fun awaitAnalysis(maxDuration: Duration, pollInterval: Duration) {
                // nothing to wait for
            }

            override fun alertsFor(target: String): List<SecurityAlert> {
                return emptyList()
            }

            override fun exportRecording(destination: Path) {
                // nothing to export
            }

            override fun storeReport(template: String, destination: Path) {
                // nothing to store
            }
        }
    }

    private companion object {
        private const val PARTNER = "partner"
        private const val NO_CONTENT = 204
        private const val TARGET_PORT = 50000
        private const val TARGET_PATH = "/api/scanned"
    }
}
