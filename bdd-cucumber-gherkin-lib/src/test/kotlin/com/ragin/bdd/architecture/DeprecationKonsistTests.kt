package com.ragin.bdd.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.container.KoScope
import com.lemonappdev.konsist.api.provider.KoAnnotationProvider
import com.lemonappdev.konsist.api.provider.KoNameProvider
import com.lemonappdev.konsist.api.verify.assertTrue
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Every `@Deprecated` in production code must name the major release that removes it, so no deprecation is
 * forgotten when the next major is cut.
 *
 * Agreed form: the Kotlin `@Deprecated` message contains `Will be removed in <major>.0.0`, e.g.
 * `@Deprecated(message = "Use newStep. Will be removed in 5.0.0.")`.
 *
 * - Removal happens only with a major release; the library's major follows the Spring Boot major.
 * - The deprecation window is at least three minor releases and three months, so the target is the first major
 *   released after that window, not automatically the next one.
 * - `java.lang.Deprecated` has no message and is therefore always reported; use Kotlin's `@Deprecated`.
 */
internal class DeprecationKonsistTests {
    @Test
    internal fun `Konsist Deprecation - Every deprecation in production code names its removal version`() {
        deprecatedDeclarations(scope = Konsist.scopeFromProduction())
            .assertTrue { it.namesRemovalVersion() }
    }

    @Test
    internal fun `Konsist Deprecation - Deprecations without a major removal version are reported`() {
        val fixtureScope = Konsist.scopeFromFile(path = FIXTURE_PATH)

        val reported = deprecatedDeclarations(scope = fixtureScope)
            .filterNot { it.namesRemovalVersion() }
            .map { (it as KoNameProvider).name }
            .toSet()

        assertEquals(
            expected = setOf(
                "constructorPropertyWithoutTarget",
                "withoutVersion",
                "minorTarget",
                "qualifiedWithoutTarget",
                "javaDeprecated",
                "nestedWithoutTarget",
            ),
            actual = reported,
        )
    }

    private fun deprecatedDeclarations(scope: KoScope): List<KoAnnotationProvider> {
        return scope.declarations(includeNested = true, includeLocal = true)
            .filterIsInstance<KoAnnotationProvider>()
            .filter { declaration -> declaration.annotations.any { it.name in DEPRECATED_NAMES } }
    }

    private fun KoAnnotationProvider.namesRemovalVersion(): Boolean {
        return annotations
            .filter { it.name in DEPRECATED_NAMES }
            .all { it.fullyQualifiedName != JAVA_DEPRECATED && REMOVAL_VERSION.containsMatchIn(input = it.text) }
    }

    private companion object {
        const val FIXTURE_PATH =
            "bdd-cucumber-gherkin-lib/src/test/resources/architecture/deprecation/DeprecationSamples.kt"
        const val JAVA_DEPRECATED = "java.lang.Deprecated"
        val DEPRECATED_NAMES = setOf("Deprecated", "kotlin.Deprecated", JAVA_DEPRECATED)
        val REMOVAL_VERSION = Regex(pattern = """Will be removed in \d+\.0\.0""")
    }
}
