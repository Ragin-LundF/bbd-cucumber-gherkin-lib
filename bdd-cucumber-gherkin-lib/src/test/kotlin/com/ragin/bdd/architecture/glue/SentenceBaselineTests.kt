package com.ragin.bdd.architecture.glue

import com.ragin.bdd.cucumber.constants.BddLibConfigConstants.Base.BASE_PACKAGE
import io.cucumber.java.After
import io.cucumber.java.AfterAll
import io.cucumber.java.AfterStep
import io.cucumber.java.Before
import io.cucumber.java.BeforeAll
import io.cucumber.java.BeforeStep
import io.cucumber.java.ParameterType
import io.cucumber.java.StepDefinitionAnnotation
import org.springframework.core.io.support.PathMatchingResourcePatternResolver
import org.springframework.core.type.classreading.CachingMetadataReaderFactory
import java.io.File
import java.lang.reflect.Method
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.fail

/**
 * Feature files of consuming projects depend on the exact text and parameter types of every sentence,
 * on the hooks and on the parameter types of the library. This test compares all of them with the
 * checked-in baseline `src/test/resources/architecture/sentence-baseline.txt`, so a changed sentence
 * shows up here and not in a consumer's build.
 *
 * After an intended change, regenerate the baseline and review its diff:
 * ```
 * BDD_UPDATE_SENTENCE_BASELINE=true ./gradlew :bdd-cucumber-gherkin-lib:test --tests '*SentenceBaselineTests' --rerun
 * ```
 * The regeneration run fails on purpose, so a variable left exported cannot silently accept changes. It writes
 * relative to the working directory, which Gradle sets to the module folder.
 *
 * Hook and parameter-type lines contain `Class#method`, so renaming a hook method also needs a regeneration.
 */
internal class SentenceBaselineTests {
    @Test
    internal fun `steps, hooks and parameter types match the baseline`() {
        val actual = glueMethods().flatMap { method -> entriesOf(method = method) }.sorted()

        if (System.getenv(UPDATE_VARIABLE).toBoolean()) {
            File(BASELINE_FILE).writeText(text = actual.joinToString(separator = "\n", postfix = "\n"))
            fail(
                message = "Baseline regenerated at $BASELINE_FILE. Review the diff and rerun without $UPDATE_VARIABLE."
            )
        }

        val expected = baselineLines()
        val missing = expected - actual.toSet()
        val unexpected = actual - expected.toSet()
        if (missing.isNotEmpty() || unexpected.isNotEmpty()) {
            fail(message = diffMessage(missing = missing, unexpected = unexpected))
        }
        assertEquals(expected = expected, actual = actual, message = "Duplicate entries differ from the baseline")
    }

    private fun glueMethods(): List<Method> {
        val pattern = "classpath*:${BASE_PACKAGE.replace(oldChar = '.', newChar = '/')}/**/*.class"
        val metadataReaderFactory = CachingMetadataReaderFactory()

        return PathMatchingResourcePatternResolver().getResources(pattern).flatMap { resource ->
            val className = metadataReaderFactory.getMetadataReader(resource).classMetadata.className
            Class.forName(className, false, javaClass.classLoader).declaredMethods.toList()
        }
    }

    private fun entriesOf(method: Method): List<String> {
        val location = "${method.declaringClass.simpleName}#${method.name}"
        val parameters = method.genericParameterTypes.joinToString(separator = ", ") { type -> type.typeName }

        val annotations = method.annotations.flatMap { annotation -> unwrapRepeated(annotation = annotation) }

        return annotations.mapNotNull { annotation ->
            when (annotation) {
                is Before -> "hook | Before | order=${annotation.order} | tags=${annotation.value} | $location"
                is After -> "hook | After | order=${annotation.order} | tags=${annotation.value} | $location"
                is BeforeStep -> "hook | BeforeStep | order=${annotation.order} | tags=${annotation.value} | $location"
                is AfterStep -> "hook | AfterStep | order=${annotation.order} | tags=${annotation.value} | $location"
                is BeforeAll -> "hook | BeforeAll | order=${annotation.order} | $location"
                is AfterAll -> "hook | AfterAll | order=${annotation.order} | $location"
                is ParameterType -> parameterTypeEntryOf(annotation = annotation, method = method, location = location)
                else -> stepEntryOf(annotation = annotation, parameters = parameters)
            }
        }
    }

    // The return type is contract: consumers' own steps using the parameter type bind to it.
    private fun parameterTypeEntryOf(annotation: ParameterType, method: Method, location: String): String {
        val name = annotation.name.ifEmpty { method.name }
        return "parameter-type | $name | ${annotation.value} | ${method.genericReturnType.typeName} | $location"
    }

    private fun stepEntryOf(annotation: Annotation, parameters: String): String? {
        val type = annotation.annotationClass.java
        if (!type.isAnnotationPresent(StepDefinitionAnnotation::class.java)) {
            return null
        }
        val expression = type.getMethod("value").invoke(annotation)
        return "step | ${type.simpleName} | $expression | ($parameters)"
    }

    // A repeated step annotation (two @When on one method) is stored inside its container annotation.
    private fun unwrapRepeated(annotation: Annotation): List<Annotation> {
        val value = annotation.annotationClass.java.declaredMethods.singleOrNull { method -> method.name == "value" }
        val repeated = value?.takeIf { method -> method.returnType.componentType?.isAnnotation == true }
        return (repeated?.invoke(annotation) as? Array<*>)?.filterIsInstance<Annotation>() ?: listOf(annotation)
    }

    private fun baselineLines(): List<String> {
        val baseline = assertNotNull(
            actual = javaClass.getResource(BASELINE_RESOURCE),
            message = "Baseline $BASELINE_RESOURCE is missing, generate it with $UPDATE_VARIABLE=true"
        )
        return baseline.readText().lines().filter { line -> line.isNotBlank() }
    }

    private fun diffMessage(missing: List<String>, unexpected: List<String>): String {
        return buildString {
            appendLine("Steps, hooks or parameter types differ from $BASELINE_RESOURCE.")
            appendLine("Consumers' feature files may break. If the change is intended, regenerate the baseline with")
            appendLine("$UPDATE_VARIABLE=true (see SentenceBaselineTests) and review its diff.")
            missing.forEach { line -> appendLine("- missing:    $line") }
            unexpected.forEach { line -> appendLine("+ unexpected: $line") }
        }
    }

    private companion object {
        private const val UPDATE_VARIABLE = "BDD_UPDATE_SENTENCE_BASELINE"
        private const val BASELINE_RESOURCE = "/architecture/sentence-baseline.txt"
        private const val BASELINE_FILE = "src/test/resources$BASELINE_RESOURCE"
    }
}
