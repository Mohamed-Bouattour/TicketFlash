package com.ticketflash.gateway;

import java.security.Principal;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import reactor.core.publisher.Mono;

/** Qui compte-t-on ? Le client connecte, sinon son adresse IP. Les compteurs sont dans Redis. */
@Configuration
public class RateLimitConfig {

    @Bean
    KeyResolver clientKey() {
        return exchange -> exchange.getPrincipal().map(Principal::getName).map(name -> "user:" + name)
                .switchIfEmpty(Mono.fromSupplier(() ->
                        "ip:" + exchange.getRequest().getRemoteAddress().getAddress().getHostAddress()));
    }
}
