package com.ragin.bdd.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.container.KoScope
import com.lemonappdev.konsist.api.provider.KoAnnotationProvider
import com.lemonappdev.konsist.api.provider.KoNameProvider
import com.lemonappdev.konsist.api.verify.assertTrue
import java.io.File
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Every `@Deprecated` in production code must name the release that removes it, so no deprecation is forgotten
 * when that release is cut. See also `.ai/instructions/coding-guidelines.md`.
 *
 * Agreed form: the `message` of Kotlin's `@Deprecated` (named or first positional argument) contains
 * `Will be removed in <major>.<minor>.0`, e.g. `@Deprecated(message = "Use newStep. Will be removed in 4.5.0.")`.
 * The target must be later than the major.minor of `version` in `gradle.properties`.
 *
 * - The deprecation window is at least three minor releases and three months; the target is the first release
 *   after that window.
 * - The library's major follows the Spring Boot major.
 * - `java.lang.Deprecated` has no `message` and is therefore always reported; use Kotlin's `@Deprecated`.
 *
 * Not checked: `@Deprecated` on a primary constructor, on property accessors, and deprecation through a
 * typealias or import alias of the annotation.
 */
internal class DeprecationKonsistTests {
    @Test
    internal fun `Konsist Deprecation - Every deprecation in production code names a future release`() {
        val productionScope = Konsist.scopeFromProduction()
        // assertTrue passes on an empty list, so make sure the scope really covers every library module.
        assertTrue(
            actual = productionScope.files.map { it.moduleName }.toSet().containsAll(elements = LIBRARY_MODULES),
            message = "Production scope misses a library module: $LIBRARY_MODULES"
        )

        val currentVersion = currentVersion()
        deprecatedDeclarations(scope = productionScope)
            .assertTrue { it.namesRemovalAfter(currentVersion = currentVersion) }
    }

    @Test
    internal fun `Konsist Deprecation - Deprecations without a future release in the message are reported`() {
        val deprecated = deprecatedDeclarations(scope = Konsist.scopeFromFile(path = FIXTURE_PATH))

        val reported = deprecated.filterNot { it.namesRemovalAfter(currentVersion = FIXTURE_VERSION) }

        assertEquals(
            expected = setOf(
                "compliantConstructorProperty",
                "compliantPositional",
                "compliantNamed",
                "compliantMinorTarget",
            ) + REPORTED_FIXTURE_NAMES,
            actual = namesOf(declarations = deprecated),
        )
        assertEquals(expected = REPORTED_FIXTURE_NAMES, actual = namesOf(declarations = reported))
    }

    private fun deprecatedDeclarations(scope: KoScope): List<KoAnnotationProvider> {
        return scope.declarations(includeNested = true, includeLocal = true)
            .filterIsInstance<KoAnnotationProvider>()
            .filter { declaration -> declaration.annotations.any { it.name == DEPRECATED_NAME } }
    }

    private fun KoAnnotationProvider.namesRemovalAfter(currentVersion: KotlinVersion): Boolean {
        return annotations
            .filter { it.name == DEPRECATED_NAME }
            .all { annotation ->
                val message = annotation.arguments.firstOrNull { it.name == "message" }
                    ?: annotation.arguments.firstOrNull()?.takeIf { it.name.isEmpty() }
                val target = message?.value
                    ?.let { REMOVAL_VERSION.find(input = it) }
                    ?.destructured
                    ?.let { (major, minor) -> KotlinVersion(major = major.toInt(), minor = minor.toInt()) }
                target != null && target > currentVersion
            }
    }

    private fun namesOf(declarations: List<KoAnnotationProvider>): Set<String> {
        return declarations.filterIsInstance<KoNameProvider>().map { it.name }.toSet()
    }

    private fun currentVersion(): KotlinVersion {
        val properties = Properties()
        File(Konsist.projectRootPath, "gradle.properties").reader().use { properties.load(it) }
        val (major, minor) = properties.getProperty("version").split('.')
        return KotlinVersion(major = major.toInt(), minor = minor.toInt())
    }

    private companion object {
        const val FIXTURE_PATH =
            "bdd-cucumber-gherkin-lib/src/test/resources/architecture/deprecation/DeprecationSamples.kt"
        const val DEPRECATED_NAME = "Deprecated"
        val FIXTURE_VERSION = KotlinVersion(major = 4, minor = 0)
        val REMOVAL_VERSION = Regex(pattern = """Will be removed in (\d+)\.(\d+)\.0\b""")
        val LIBRARY_MODULES = setOf(
            "bdd-cucumber-gherkin-lib-core",
            "bdd-cucumber-gherkin-lib-db",
            "bdd-cucumber-gherkin-lib-rest",
            "bdd-cucumber-gherkin-lib-security",
            "bdd-cucumber-gherkin-lib-security-core",
            "bdd-cucumber-gherkin-lib-security-cve",
            "bdd-cucumber-gherkin-lib-security-cve-core",
        )
        val REPORTED_FIXTURE_NAMES = setOf(
            "constructorPropertyWithoutTarget",
            "withoutVersion",
            "patchTarget",
            "releasedTarget",
            "targetOnlyInReplaceWith",
            "qualifiedWithoutTarget",
            "javaDeprecated",
            "javaDeprecatedWithText",
            "nestedWithoutTarget",
        )
    }
}
