

package com.api.gateway.filter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.stereotype.Component;

import reactor.core.publisher.Mono;

@Component
public class LoggingFilter implements GlobalFilter {

    private static final Logger log = LoggerFactory.getLogger(LoggingFilter.class);

    @Override
    public Mono<Void> filter(org.springframework.web.server.ServerWebExchange exchange,
                             org.springframework.cloud.gateway.filter.GatewayFilterChain chain) {

        long startTime = System.currentTimeMillis();

        String path = exchange.getRequest().getURI().getPath();
        String method = exchange.getRequest().getMethod().name();

        log.info("➡️ Incoming Request: {} {}", method, path);

        return chain.filter(exchange).then(
            Mono.fromRunnable(() -> {
                long time = System.currentTimeMillis() - startTime;

                int status = exchange.getResponse().getStatusCode().value();

                log.info("⬅️ Response: {} | Time: {} ms", status, time);
            })
        );
    }
}
