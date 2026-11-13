package com.anupam.claimsai.config;

import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@Configuration(proxyBeanMethods = false)
@EntityScan(basePackages = "com.anupam.claimsai.entity")
@EnableJpaRepositories(basePackages = "com.anupam.claimsai.repository")
public class ClaimsPersistenceConfig {
}
