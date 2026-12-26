package com.ticketflash.gateway;

import java.security.Principal;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/** Transmet l'identite verifiee aux services. Un X-User-Id envoye par le client est toujours efface. */
@Component
public class UserHeaderFilter implements GlobalFilter {

    static final String USER_HEADER = "X-User-Id";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        return exchange.getPrincipal().map(Principal::getName).defaultIfEmpty("")
                .flatMap(user -> chain.filter(exchange.mutate().request(request -> request.headers(headers -> {
                    headers.remove(USER_HEADER);
                    if (!user.isEmpty()) {
                        headers.set(USER_HEADER, user);
                    }
                })).build()));
    }
}
