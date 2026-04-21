package com.api.gateway.filter;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpRequestDecorator;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import io.jsonwebtoken.Claims;
import reactor.core.publisher.Mono;

@Component
public class JwtAuthenticationFilter implements GlobalFilter, Ordered {

    private final JwtUtil jwtUtil;

    public JwtAuthenticationFilter(JwtUtil jwtUtil) {
        this.jwtUtil = jwtUtil;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        System.out.println("REQUEST PATH: " + path);

        // ✅ Public endpoints (no authentication)
        if (path.startsWith("/auth/") || path.startsWith("/posts") || path.startsWith("/orders")) {
            return chain.filter(exchange);
        }

        // 🔐 Authentication-only endpoints
        if (path.startsWith("/profile/")) {
            return validateJwt(exchange, chain, false);
        }

        // 🔐 Authorization-required endpoints (role check)
        if (path.startsWith("/admin/")) {
            return validateJwt(exchange, chain, true);
        }

        // Default: allow without auth
        return chain.filter(exchange);
    }

    /**
     * Validate JWT and optionally enforce role-based authorization.
     *
     * @param exchange current exchange
     * @param chain    filter chain
     * @param checkRole whether to enforce role check
     * @return Mono<Void>
     */
    private Mono<Void> validateJwt(ServerWebExchange exchange, GatewayFilterChain chain, boolean checkRole) {
        String authHeader = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);

        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            System.out.println("❌ Missing or invalid Authorization header");
            exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
            return exchange.getResponse().setComplete();
        }

        String token = authHeader.substring(7);

        try {
            Claims claims = jwtUtil.validateToken(token);
            System.out.println("✅ VALID USER: " + claims.getSubject());

            if (checkRole) {
                String role = String.valueOf(claims.get("role"));
                if (!"ADMIN".equalsIgnoreCase(role)) {
                    System.out.println("❌ Unauthorized role: " + role);
                    exchange.getResponse().setStatusCode(HttpStatus.FORBIDDEN);
                    return exchange.getResponse().setComplete();
                }
            }

            // ✅ Build new mutable headers
            HttpHeaders headers = new HttpHeaders();
            headers.putAll(exchange.getRequest().getHeaders());
            headers.set("X-User-Id", claims.getSubject());
            headers.set("X-Role", String.valueOf(claims.get("role")));

            // ❌ Strip Authorization header so downstream services don’t see the JWT
            headers.remove(HttpHeaders.AUTHORIZATION);

            // ✅ Decorate the request with new headers
            ServerHttpRequest mutatedRequest = new ServerHttpRequestDecorator(exchange.getRequest()) {
                @Override
                public HttpHeaders getHeaders() {
                    return headers;
                }
            };

            return chain.filter(exchange.mutate().request(mutatedRequest).build());

        } catch (Exception e) {
            System.out.println("❌ JWT ERROR: " + e.getMessage());
            e.printStackTrace();
            exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
            return exchange.getResponse().setComplete();
        }
    }

    @Override
    public int getOrder() {
        return -1; // run before routing
    }
}
