package com.anupam.claimsai.outbox;

import com.anupam.claimsai.config.OutboxProperties;
import com.anupam.claimsai.mock.claimscenter.DemoClaimSystemGateway;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Chooses the mock client (default) or the REST client when claims.outbox.claim-system-url is configured. */
@Configuration(proxyBeanMethods = false)
public class ClaimSystemClientConfig {

    @Bean
    public ClaimSystemClient claimSystemClient(OutboxProperties props,
                                               ObjectProvider<DemoClaimSystemGateway> demoGateway) {
        if (props.restConfigured()) {
            return new RestClaimSystemClient(props);
        }
        DemoClaimSystemGateway gateway = demoGateway.getIfAvailable();
        return gateway != null ? gateway : new MockClaimSystemClient();
    }
}
