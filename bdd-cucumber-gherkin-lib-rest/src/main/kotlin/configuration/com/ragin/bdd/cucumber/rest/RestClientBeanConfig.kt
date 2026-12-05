package configuration.com.ragin.bdd.cucumber.rest

import com.ragin.bdd.cucumber.config.BddProperties
import com.ragin.bdd.cucumber.rest.httpclient.BddRestClient
import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.context.ApplicationContext
import org.springframework.context.annotation.Bean

/**
 * Registers the HTTP client of the REST glue, so that the consuming project does not have to
 * configure one in its `@CucumberContextConfiguration` class.
 */
@AutoConfiguration
class RestClientBeanConfig {
    @Bean
    @ConditionalOnMissingBean(BddRestClient::class)
    fun bddRestClient(bddProperties: BddProperties, applicationContext: ApplicationContext): BddRestClient {
        return BddRestClient(bddProperties = bddProperties, applicationContext = applicationContext)
    }
}
