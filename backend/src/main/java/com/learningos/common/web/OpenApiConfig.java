package com.learningos.common.web;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI learningOsOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Learning OS API")
                        .version("0.1.0")
                        .description("REST API contract for Learning OS backend (Stage 1: Workspace, Knowledge Tree, Inbox)."));
    }
}
