package com.ragin.bdd.cucumbertests.extension

import com.ragin.bdd.cucumber.config.BddProperties
import com.ragin.bdd.cucumber.core.BaseCucumberCore
import com.ragin.bdd.cucumber.utils.BddJsonUtils

/**
 * Glue as a consumer project writes it on top of [BaseCucumberCore]: it uses the protected helpers
 * and maps its own file prefix by overriding [getFilePath].
 *
 * Kept compiling and green on purpose, so that refactorings of the base class cannot silently drop
 * a member or an override dispatch that consumers rely on.
 */
class ExtensionCoreGlue(
    jsonUtils: BddJsonUtils,
    bddProperties: BddProperties
) : BaseCucumberCore(
    jsonUtils = jsonUtils,
    bddProperties = bddProperties
) {
    fun readText(path: String): String {
        return readFileAsString(path = path)
    }

    fun readBytes(path: String): ByteArray {
        return readFileAsByteArray(path = path)
    }

    fun assertSameJson(expected: String?, actual: String?) {
        assertJSONisEqual(expected = expected, actual = actual)
    }

    fun assertSameJsonWithoutOptions(expected: String?, actual: String?) {
        jsonUtils.assertJsonEquals(expectedJSON = expected, actualJSON = actual)
    }

    fun report(line: String) {
        reporter.summary(line = line)
    }

    fun configuredServerHost(): String? {
        return bddProperties.server?.host
    }

    override fun getFilePath(path: String): String {
        return super.getFilePath(path = path.replace(oldValue = FIXTURE_PREFIX, newValue = FIXTURE_FOLDER))
    }

    private companion object {
        private const val FIXTURE_PREFIX = "fixtures:"
        private const val FIXTURE_FOLDER = "extension/"
    }
}
