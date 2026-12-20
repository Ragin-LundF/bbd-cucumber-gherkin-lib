package configuration.com.ragin.bdd.cucumber.rest

import com.ragin.bdd.cucumber.config.BddProperties
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.AnnotationConfigApplicationContext
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

internal class RestClientBeanConfigTests {
    @Test
    fun `backs off without BddProperties`() {
        // refresh() throws if the context fails to start
        AnnotationConfigApplicationContext(RestClientBeanConfig::class.java).use { context ->
            assertFalse(actual = context.containsBean("bddRestClient"))
        }
    }

    @Test
    fun `creates the client with BddProperties`() {
        // user configuration first, as Spring Boot orders it before auto-configurations
        AnnotationConfigApplicationContext(
            PropertiesConfig::class.java,
            RestClientBeanConfig::class.java
        ).use { context ->
            assertTrue(actual = context.containsBean("bddRestClient"))
        }
    }

    @EnableConfigurationProperties(BddProperties::class)
    internal class PropertiesConfig
}
