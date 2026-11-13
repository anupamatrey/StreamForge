package com.anupam.claimsai.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI claimsOpenApi() {
        return new OpenAPI().info(new Info()
                .title("AI Auto Claims Processing API")
                .version("v1")
                .description("Claims, file upload, review and reporting endpoints."));
    }
}
