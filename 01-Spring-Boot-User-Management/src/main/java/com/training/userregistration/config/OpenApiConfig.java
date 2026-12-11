package com.training.userregistration.config;

import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;

@Configuration
@OpenAPIDefinition(info = @Info(
        title = "User Registration API",
        version = "1.0",
        description = "Beginner Spring Boot user registration and CRUD API"
))
public class OpenApiConfig {
}
