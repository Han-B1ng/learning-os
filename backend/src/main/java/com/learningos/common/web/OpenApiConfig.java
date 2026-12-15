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
                        .version("3.1.0")
                        .description("REST API contract for Learning OS V3.1 (Workspaces, Knowledge Tree, Tasks, Cycles, Reviews, Multi-user Auth, MCP & Bootstrap)."));
    }
}
