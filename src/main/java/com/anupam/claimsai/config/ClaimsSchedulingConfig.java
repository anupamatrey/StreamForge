package com.anupam.claimsai.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Enables @Scheduled beans used by the outbox worker and the claim finalization sweep. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
public class ClaimsSchedulingConfig {
}
