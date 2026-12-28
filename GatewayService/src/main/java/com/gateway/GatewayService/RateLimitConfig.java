package com.gateway.GatewayService;

import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import java.util.Base64;

@Configuration
public class RateLimitConfig {

    @Bean
    public KeyResolver userKeyResolver(@Value("${jwt.secret}") String secret,
                                       @Value("${jwt.issuer}") String issuer) {
        SecretKey key = Keys.hmacShaKeyFor(Base64.getDecoder().decode(secret));

        return exchange -> {
            String header = exchange.getRequest().getHeaders().getFirst("Authorization");
            if (header == null || !header.startsWith("Bearer ")) return Mono.empty();
            try {
                String userId = Jwts.parser().verifyWith(key).requireIssuer(issuer).build()
                        .parseSignedClaims(header.substring(7))
                        .getPayload().getSubject();
                return Mono.justOrEmpty(userId);
            } catch (JwtException | IllegalArgumentException e) {
                return Mono.empty();
            }
        };
    }
}