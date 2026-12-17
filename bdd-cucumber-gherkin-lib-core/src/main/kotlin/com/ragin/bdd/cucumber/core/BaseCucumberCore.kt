package com.ragin.bdd.cucumber.core

import com.ragin.bdd.cucumber.config.BddProperties
import com.ragin.bdd.cucumber.utils.BddJsonUtils
import com.ragin.bdd.cucumber.utils.ScenarioReporter
import org.springframework.stereotype.Component
import java.io.FileNotFoundException
import java.io.IOException
import java.nio.charset.StandardCharsets

@Component
open class BaseCucumberCore(protected val jsonUtils: BddJsonUtils, protected val bddProperties: BddProperties) {
    /**
     * The only sanctioned way to write user-visible output from a glue class.
     *
     * Writes short summary lines that stay visible in the report and on the console, and attaches
     * payloads as collapsed blocks. See [ScenarioReporter].
     */
    protected val reporter = ScenarioReporter(options = bddProperties.logging)

    /**
     * Handle BearerToken
     *
     * @param defaultBearerToken default Bearer token
     */
    open fun setDefaultBearerToken(defaultBearerToken: String?) {
        val configuredDefaultBearerToken = bddProperties.authorization?.bearerToken?.default
        if (!configuredDefaultBearerToken.isNullOrEmpty()) {
            ScenarioStateContext.defaultBearerToken = configuredDefaultBearerToken
        }
        ScenarioStateContext.bearerToken = if (ScenarioStateContext.bearerToken.isNullOrEmpty()) {
            defaultBearerToken
        } else {
            ScenarioStateContext.bearerToken
        }
    }

    open fun getFilePath(path: String): String {
        return if (path.startsWith(prefix = KEYWORD_ABSOLUTE_PATH)) {
            var prefixLength = KEYWORD_ABSOLUTE_PATH.length
            if (path.startsWith(prefix = "$KEYWORD_ABSOLUTE_PATH/")) {
                prefixLength += 1
            }
            path.substring(startIndex = prefixLength)
        } else {
            ScenarioStateContext.fileBasePath + path
        }
    }

    /**
     * Read file and return content as String.
     * If the path contains the reserved word "absolutePath:" it tries to resolve the file from the classpath root.
     *
     * @param path              Path to file
     * @return Content of file as String
     * @throws java.io.IOException      Error while reading file
     */
    @Throws(IOException::class)
    protected fun readFileAsString(path: String): String {
        val name = getFilePath(path = path)
        val resourceAsStream = javaClass.classLoader.getResourceAsStream(name)
            ?: throw FileNotFoundException("Could not find the file $name in the class path.")
        return resourceAsStream.use { stream -> stream.readBytes() }.toString(charset = StandardCharsets.UTF_8)
    }

    /**
     * Read file and return content as ByteArray.
     * If the path contains the reserved word "absolutePath:" it tries to resolve the file from the classpath root.
     *
     * @param path              Path to file
     * @return Content of file as ByteArray
     * @throws IOException      Error while reading file
     */
    @Throws(IOException::class)
    protected fun readFileAsByteArray(path: String): ByteArray {
        val name = getFilePath(path = path)
        val resourceAsStream = javaClass.classLoader.getResourceAsStream(name)
            ?: throw FileNotFoundException("Could not find the file $name in the class path.")
        return resourceAsStream.use { stream -> stream.readBytes() }
    }

    /**
     * Assert that JSONs are equal
     *
     * @param expected  expected JSON
     * @param actual    actual JSON
     */
    protected fun assertJSONisEqual(expected: String?, actual: String?) {
        jsonUtils.assertJsonEquals(expectedJSON = expected, actualJSON = actual)
    }

    companion object {
        private const val KEYWORD_ABSOLUTE_PATH = "absolutePath:"
    }
}
