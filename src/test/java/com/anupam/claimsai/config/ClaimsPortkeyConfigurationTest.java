package com.anupam.claimsai.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.env.MockEnvironment;

class ClaimsPortkeyConfigurationTest {

    private MockEnvironment environment() throws IOException {
        MockEnvironment environment = new MockEnvironment();
        new YamlPropertySourceLoader().load("application", new ClassPathResource("application.yml"))
                .forEach(environment.getPropertySources()::addLast);
        return environment;
    }

    @Test
    void claimsUseSharedConfigByDefault() throws IOException {
        MockEnvironment environment = environment().withProperty("PORTKEY_CONFIG_ID", "shared-config");

        assertThat(environment.getProperty("claims.ai.portkey-config-id")).isEqualTo("shared-config");
    }

    @Test
    void claimsCanDisableSharedConfig() throws IOException {
        MockEnvironment environment = environment().withProperty("PORTKEY_CONFIG_ID", "shared-config")
                .withProperty("CLAIMS_AI_PORTKEY_CONFIG_ID", "");

        assertThat(environment.getProperty("claims.ai.portkey-config-id")).isEmpty();
    }

    @Test
    void claimsCanUseTheirOwnConfig() throws IOException {
        MockEnvironment environment = environment().withProperty("PORTKEY_CONFIG_ID", "shared-config")
                .withProperty("CLAIMS_AI_PORTKEY_CONFIG_ID", "claims-config");

        assertThat(environment.getProperty("claims.ai.portkey-config-id")).isEqualTo("claims-config");
    }

    @Test
    void reasoningSettingBindsAsOptionalBoolean() throws IOException {
        MockEnvironment environment = environment();
        ClaimsAiProperties defaults = Binder.get(environment)
                .bind("claims.ai", Bindable.of(ClaimsAiProperties.class)).get();
        assertThat(defaults.reasoningEnabled()).isNull();

        environment.setProperty("CLAIMS_AI_REASONING_ENABLED", "false");
        ClaimsAiProperties disabled = Binder.get(environment)
                .bind("claims.ai", Bindable.of(ClaimsAiProperties.class)).get();
        assertThat(disabled.reasoningEnabled()).isFalse();
    }
}
