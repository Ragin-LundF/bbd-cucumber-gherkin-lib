# Migration guide

## 3.x → 4.0.0

4.0.0 requires **Spring Boot 4.2** or later. Spring Boot 4.2 deprecated `TestRestTemplate` and will remove it in
4.4, and Spring Framework 7.1 deprecated `RestTemplate` together with its error handlers. The library therefore
sends its HTTP requests with Spring's `RestClient` now. Feature files, step sentences and the `cucumberTest.*`
configuration are unchanged.

### 1. Update Spring Boot

Raise Spring Boot in your project to 4.2.0 or later. Older Spring Boot versions are not supported anymore.

### 2. Remove `@AutoConfigureTestRestTemplate` (recommended)

The library registers its REST client (`BddRestClient`) by auto-configuration, so the
`@CucumberContextConfiguration` class no longer needs a `TestRestTemplate`:

```kotlin
@CucumberContextConfiguration
@ContextConfiguration(classes = [Application::class, BddJsonUtils::class], loader = SpringBootContextLoader::class)
@ConfigurationPropertiesScan("com.ragin.bdd.cucumber.config")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
// @AutoConfigureTestRestTemplate   <- remove
class CreateContextHooks {
    @Before
    fun springDummyForConfiguration() = Unit
}
```

Keeping the annotation does no harm until Spring Boot 4.4 removes it, but the library does not use the
`TestRestTemplate` it creates. If your own project code does not use `org.springframework.boot:spring-boot-resttestclient`
anymore, you can remove that dependency as well.

Nothing else is needed for the standard setup. The rest of this guide only applies if you extend the library.

### 3. Custom glue classes that extend the REST glue

Only relevant if you extend `BaseRESTExecutionGlue`, `WhenRESTExecutionGlue` or `WhenRESTManipulationGlue`.

| 3.x                                                      | 4.0.0                                                                      |
|----------------------------------------------------------|----------------------------------------------------------------------------|
| constructor parameter `restTemplate: TestRestTemplate`   | `restClient: BddRestClient` (`com.ragin.bdd.cucumber.rest.httpclient`)     |
| property `restTemplate`                                  | `restClient`; the Spring `RestClient` itself is `restClient.client`        |
| `restTemplate.restTemplate.requestFactory = ...`         | `restClient.rebuild()` (builds a new client with the current proxy/SSL settings) |
| `restTemplate.exchange(url, method, HttpEntity(body, headers), String::class.java)` | `exchange(httpMethod = method, url = url, headers = headers, body = body)` |
| protected property `clientHttpRequestFactory`            | removed; use `ClientHttpRequestFactory(bddProperties).createRequestFactory()` if you need one |

Before:

```kotlin
class MyGlue(jsonUtils: BddJsonUtils, bddProperties: BddProperties, restTemplate: TestRestTemplate) :
    BaseRESTExecutionGlue(jsonUtils = jsonUtils, bddProperties = bddProperties, restTemplate = restTemplate)
```

After:

```kotlin
class MyGlue(jsonUtils: BddJsonUtils, bddProperties: BddProperties, restClient: BddRestClient) :
    BaseRESTExecutionGlue(jsonUtils = jsonUtils, bddProperties = bddProperties, restClient = restClient)
```

`exchange(...)` returns the response with any status as a `ResponseEntity<String>`. A 4xx or 5xx no longer throws
`HttpServerErrorException`; the status is checked by the steps.

### 4. Custom `SecurityScanHooks`

Only relevant if you extend or construct `SecurityScanHooks` yourself: the parameters
`bddProperties: BddProperties` and `restTemplate: TestRestTemplate` are replaced by `restClient: BddRestClient`.

### 5. Replacing the HTTP client

To customize the client (interceptors, message converters, ...), define your own bean of type `BddRestClient`. The
library's bean is only created when none exists.
