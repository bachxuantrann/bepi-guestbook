package dev.onlybepi.guestbook.security;

import static org.assertj.core.api.Assertions.assertThat;

import dev.onlybepi.guestbook.security.SecurityConfig.SecurityProperties;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class SecurityPropertiesTest {

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(SecurityProperties.class)
    static class Config {}

    private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(Config.class);

    @Test
    void bindsApiClientIdFromConfiguration() {
        runner.withPropertyValues("guestbook.security.api-client-id=notes-api")
                .run(context -> assertThat(
                                context.getBean(SecurityProperties.class).apiClientId())
                        .isEqualTo("notes-api"));
    }

    @Test
    void failsAtStartupWhenApiClientIdIsMissing() {
        runner.run(context ->
                assertThat(context).hasFailed().getFailure().rootCause().hasMessageContaining("apiClientId"));
    }

    @Test
    void failsAtStartupWhenApiClientIdIsBlank() {
        runner.withPropertyValues("guestbook.security.api-client-id= ")
                .run(context -> assertThat(context).hasFailed());
    }
}
