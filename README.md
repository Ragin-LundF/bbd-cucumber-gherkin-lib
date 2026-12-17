# Cucumber REST Gherkin library

![Java CI with Gradle](https://github.com/Ragin-LundF/bbd-cucumber-gherkin-lib/workflows/Java%20CI%20with%20Gradle/badge.svg)
[![Quality Gate Status](https://sonarcloud.io/api/project_badges/measure?project=Ragin-LundF_bbd-cucumber-gherkin-lib&metric=alert_status)](https://sonarcloud.io/dashboard?id=Ragin-LundF_bbd-cucumber-gherkin-lib)

A [Cucumber](https://cucumber.io) / [Gherkin](https://cucumber.io/docs/gherkin/) step library for [Behaviour-Driven Development (BDD)](https://cucumber.io/docs/bdd/) of Spring Boot REST APIs and database interactions.

It ships pre-built step definitions so tests can be written in plain Gherkin without custom step code for the common cases.

## What it does

### REST API testing
- Execute **GET, POST, PUT, PATCH, DELETE** calls against any base URL
- Configure **authentication** (Bearer tokens, per-user credentials) in one `Given` step
- Set a **base path** once in `Background` and use short relative paths in all scenarios
- Call an app that listens on **several ports** (e.g. the actuator/management port) with plain
  paths — every web server is detected automatically, so no protocol, host or port in the tests
- Validate **HTTP status codes**, **response headers**, and **response bodies** against inline JSON or JSON files
- **Readable output**: one summary line per call on the console, and a report where bodies,
  headers and query results are collapsed, titled and formatted — with credentials obfuscated

### JSON validation
- Exact matching and **[JSON-Unit](https://github.com/Ragin-LundF/bbd-cucumber-gherkin-lib/wiki/JSON-Unit)** flexible matchers (e.g. `${json-unit.matches:isValidUUID}`)
- Custom matchers for domain-specific assertions

### Context & data flow
- **[ScenarioContext](https://github.com/Ragin-LundF/bbd-cucumber-gherkin-lib/wiki/Concepts#scenariocontext)**: pass values between steps within a scenario
- **`${key}` placeholder substitution** in URLs and request bodies for dynamic path construction
- Store and read response fields for chained calls

### Async & polling
- **[Polling](https://github.com/Ragin-LundF/bbd-cucumber-gherkin-lib/wiki/When-Polling)**: repeatedly call an endpoint until a condition is met
- **Timing assertions**: validate execution duration or introduce waits for async operations

### Database
- **[Database steps](https://github.com/Ragin-LundF/bbd-cucumber-gherkin-lib/wiki/Common-Database)**: Liquibase migrations, SQL execution, CSV result comparison

### Security scan (DAST)
- **[Security scan](bdd-cucumber-gherkin-lib-security/README.md)**: route the whole Cucumber run through an
  [OWASP ZAP](https://www.zaproxy.org/) proxy, attack the recorded traffic and **fail the build** on findings above a
  risk the feature file states itself — no step code, one dependency and a profile
- **[Security scan without Cucumber](bdd-cucumber-gherkin-lib-security-core/README.md)**: the same scan driven from a
  plain jUnit suite, through a scan session or a jUnit 5 extension — no Cucumber and no Spring dependency

### CVE scan of the dependencies
- **[CVE scan](bdd-cucumber-gherkin-lib-security-cve/README.md)**: scan every library on the test classpath - or the
  packaged application - for known vulnerabilities with [Trivy](https://trivy.dev/) in a Testcontainers container and
  **fail the build** from a severity the feature file states itself — one sentence, no build plugin, no SBOM
- **[CVE scan without Cucumber](bdd-cucumber-gherkin-lib-security-cve-core/README.md)**: the same scan from a plain
  jUnit suite, through a jUnit 5 extension — no Cucumber and no Spring dependency

### Dates
- **[Dynamic date generation](https://github.com/Ragin-LundF/bbd-cucumber-gherkin-lib/wiki/Common-Dates)**: past/future timestamps without hardcoded values

See [Anti-Patterns](https://cucumber.io/docs/guides/anti-patterns/) to keep feature files clean.

See [Changelog](CHANGELOG.md) for release information.

The library tests itself against a dummy Spring Boot application in the test sources.
See [bdd-cucumber-gherkin-lib/src/test](bdd-cucumber-gherkin-lib/src/test) for feature file examples and custom JSON-Unit matchers.

## How to integrate

The library is available on Maven Central.

### Maven
```xml
<dependency>
	<groupId>io.github.ragin-lundf</groupId>
	<artifactId>bdd-cucumber-gherkin-lib</artifactId>
	<version>${version.bdd-cucumber-gherkin-lib}</version>
	<scope>test</scope>
</dependency>
```

### Gradle

For all modules (REST + DB):

```groovy
dependencies {
    testImplementation "io.github.ragin-lundf:bdd-cucumber-gherkin-lib:${version.bdd-cucumber-gherkin-lib}"
}
```

For REST only modules:

```groovy
dependencies {
    testImplementation "io.github.ragin-lundf:bdd-cucumber-gherkin-lib-rest:${version.bdd-cucumber-gherkin-lib}"
}
```

For DB modules:

```groovy
dependencies {
    testImplementation "io.github.ragin-lundf:bdd-cucumber-gherkin-lib-db:${version.bdd-cucumber-gherkin-lib}"
}
```

For the security scan (in addition to REST):

```groovy
dependencies {
    testImplementation "io.github.ragin-lundf:bdd-cucumber-gherkin-lib-security:${version.bdd-cucumber-gherkin-lib}"
}
```

It is deliberately not part of the `bdd-cucumber-gherkin-lib` bundle: it needs Docker and it is only useful for the
runner that executes the scan. See [its README](bdd-cucumber-gherkin-lib-security/README.md) for the setup.

For a project that does not use Cucumber, the same scan is available without any Cucumber or Spring dependency:

```groovy
dependencies {
    testImplementation "io.github.ragin-lundf:bdd-cucumber-gherkin-lib-security-core:${version.bdd-cucumber-gherkin-lib}"
}
```

It comes in transitively with the module above, so a Cucumber project never adds it explicitly. See
[its README](bdd-cucumber-gherkin-lib-security-core/README.md) for the scan session and the jUnit 5 extension.

For the CVE scan of the dependencies, independent of the DAST scan:

```groovy
dependencies {
    testImplementation "io.github.ragin-lundf:bdd-cucumber-gherkin-lib-security-cve:${version.bdd-cucumber-gherkin-lib}"
}
```

It needs Docker as well and is not part of the bundle either. Without Cucumber, use
`bdd-cucumber-gherkin-lib-security-cve-core` instead. See [its README](bdd-cucumber-gherkin-lib-security-cve/README.md).

### Limits

Parallel scenarios are not supported. The scenario state (`ScenarioStateContext`) is global and shared by all
scenarios, so keep `cucumber.execution.parallel.enabled` off.

### Several REST clients

Besides the built-in client `default`, you can declare named clients, for example one with mutual TLS through a
Spring Boot SSL bundle. A scenario selects one with a sentence, a service can name its own:

```yaml
cucumberTest:
  clients:
    partner:
      ssl-bundle: partner-mtls        # spring.ssl.bundle.*
  services:
    partner-api:
      protocol: https
      host: partner.example.com
      path-prefixes: ["/partner"]
      client: partner                 # requests to this service use "partner"
```

```gherkin
# goes to partner-api, so it uses the client "partner"
When executing a GET call to "/partner/orders"
Given that the REST client "partner" is used
When executing a GET call to "/api/v1/status"
Given that the REST client "default" is used
```

The sentence wins over the service's client, which wins over `cucumberTest.default-client`. The choice ends with
the scenario. See the [Changelog](CHANGELOG.md) (4.1.0, "Several named REST clients") for all rules.

## Documentation

Full documentation lives in the **[Wiki](https://github.com/Ragin-LundF/bbd-cucumber-gherkin-lib/wiki)**.

| Topic                                           | Wiki page |
|-------------------------------------------------|---|
| First test from scratch                         | [Getting Started](https://github.com/Ragin-LundF/bbd-cucumber-gherkin-lib/wiki/Getting-Started) |
| Maven / Gradle / BOM setup                      | [Installation](https://github.com/Ragin-LundF/bbd-cucumber-gherkin-lib/wiki/Installation) |
| Spring context, auth, proxy, SSL, DB config     | [Configuration](https://github.com/Ragin-LundF/bbd-cucumber-gherkin-lib/wiki/Configuration) |
| ScenarioContext, file paths, URL base, keywords | [Concepts](https://github.com/Ragin-LundF/bbd-cucumber-gherkin-lib/wiki/Concepts) |
| All step signatures at a glance                 | [All Steps — Quick Reference](https://github.com/Ragin-LundF/bbd-cucumber-gherkin-lib/wiki/Steps-Reference) |
| Authentication steps                            | [Given — Authentication](https://github.com/Ragin-LundF/bbd-cucumber-gherkin-lib/wiki/Steps-Given-Authentication) |
| Request setup steps                             | [Given — Request Setup](https://github.com/Ragin-LundF/bbd-cucumber-gherkin-lib/wiki/Steps-Given) |
| HTTP call steps                                 | [When — REST Calls](https://github.com/Ragin-LundF/bbd-cucumber-gherkin-lib/wiki/Steps-When) |
| Polling steps                                   | [When — Polling](https://github.com/Ragin-LundF/bbd-cucumber-gherkin-lib/wiki/Steps-When-Polling) |
| Status code / body / header assertions          | [Then — Validation](https://github.com/Ragin-LundF/bbd-cucumber-gherkin-lib/wiki/Steps-Then-Validation) |
| Storing response values for later steps         | [Then — Context](https://github.com/Ragin-LundF/bbd-cucumber-gherkin-lib/wiki/Steps-Then-Context) |
| Async wait and timing assertions                | [Then — Timing](https://github.com/Ragin-LundF/bbd-cucumber-gherkin-lib/wiki/Steps-Then-Time) |
| Dynamic date handling                           | [Common — Dates](https://github.com/Ragin-LundF/bbd-cucumber-gherkin-lib/wiki/Steps-Common-Dates) |
| Liquibase, SQL, CSV comparison                  | [Common — Database](https://github.com/Ragin-LundF/bbd-cucumber-gherkin-lib/wiki/Steps-Common-Database) |
| Built-in and custom JSON matchers               | [JSON-Unit](https://github.com/Ragin-LundF/bbd-cucumber-gherkin-lib/wiki/JSON-Unit) |
| Security scan (DAST) setup and sentences        | [bdd-cucumber-gherkin-lib-security](bdd-cucumber-gherkin-lib-security/README.md) |
| Security scan from a plain jUnit suite          | [bdd-cucumber-gherkin-lib-security-core](bdd-cucumber-gherkin-lib-security-core/README.md) |
| CVE scan of the dependencies                    | [bdd-cucumber-gherkin-lib-security-cve](bdd-cucumber-gherkin-lib-security-cve/README.md) |
| CVE scan from a plain jUnit suite               | [bdd-cucumber-gherkin-lib-security-cve-core](bdd-cucumber-gherkin-lib-security-cve-core/README.md) |
