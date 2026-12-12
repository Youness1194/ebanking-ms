package com.ebanking.gateway_service.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;

import org.springframework.security.config.Customizer;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;

import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsConfigurationSource;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.*;
import org.springframework.security.authentication.ReactiveAuthenticationManager;
import org.springframework.security.oauth2.server.resource.authentication.ReactiveJwtAuthenticationConverterAdapter;

import java.util.Arrays;
import java.util.List;

@Configuration
public class GatewaySecurityConfig {

        @Bean
        ReactiveJwtDecoder reactiveJwtDecoder(
                        @Value("${app.security.jwt.jwk-set-uri}") String jwks,
                        @Value("${app.security.jwt.issuer}") String issuer,
                        @Value("${app.security.jwt.audience}") String audience) {
                NimbusReactiveJwtDecoder decoder = NimbusReactiveJwtDecoder.withJwkSetUri(jwks)
                                .jwsAlgorithm(
                                                org.springframework.security.oauth2.jose.jws.SignatureAlgorithm.RS256)
                                .build();

                OAuth2TokenValidator<Jwt> audienceValidator = jwt -> jwt.getAudience().contains(audience)
                                ? OAuth2TokenValidatorResult.success()
                                : OAuth2TokenValidatorResult.failure(
                                                new OAuth2Error(
                                                                "invalid_token",
                                                                "Invalid JWT audience",
                                                                null));

                decoder.setJwtValidator(
                                new DelegatingOAuth2TokenValidator<>(
                                                JwtValidators.createDefaultWithIssuer(issuer),
                                                audienceValidator));

                return decoder;
        }

        @Bean
        CorsConfigurationSource corsConfigurationSource(
                        @Value("${app.cors.allowed-origins:http://localhost:*}") String allowedOrigins) {

                CorsConfiguration config = new CorsConfiguration();

                config.setAllowedOriginPatterns(
                                Arrays.stream(allowedOrigins.split(","))
                                                .map(String::trim)
                                                .filter(origin -> !origin.isEmpty())
                                                .toList());
                config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
                config.setAllowedHeaders(List.of("*"));
                config.setExposedHeaders(List.of("Authorization"));
                config.setAllowCredentials(true);
                config.setMaxAge(3600L);

                UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();

                source.registerCorsConfiguration("/**", config);

                return source;
        }

        @Bean
        SecurityWebFilterChain securityWebFilterChain(
                        ServerHttpSecurity http) {

                JwtGrantedAuthoritiesConverter roles = new JwtGrantedAuthoritiesConverter();

                roles.setAuthoritiesClaimName("roles");
                roles.setAuthorityPrefix("ROLE_");

                JwtAuthenticationConverter jwtConverter = new JwtAuthenticationConverter();

                jwtConverter.setJwtGrantedAuthoritiesConverter(roles);

                return http
                                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                                .cors(Customizer.withDefaults())

                                .authorizeExchange(auth -> auth
                                                .pathMatchers(HttpMethod.OPTIONS, "/**")
                                                .permitAll()
                                                .pathMatchers(
                                                                "/swagger-ui.html",
                                                                "/swagger-ui/**",
                                                                "/v3/api-docs/**",
                                                                "/docs/customer/**",
                                                                "/docs/account/**",
                                                                "/docs/credit/**",
                                                                "/docs/notification/**")
                                                .permitAll()

                                                .pathMatchers(
                                                                HttpMethod.GET,
                                                                "/actuator/health")
                                                .permitAll()
                                                .pathMatchers(
                                                                "/api/customers/**",
                                                                "/api/accounts/**",
                                                                "/api/credits/**",
                                                                "/api/notifications/**")
                                                .authenticated()
						.pathMatchers(
                                                                HttpMethod.POST,
                                                                "/api/chat")
                                                .authenticated()
                                                .anyExchange().denyAll())
                                .oauth2ResourceServer(oauth -> oauth
                                                .jwt(jwt -> jwt
                                                                .jwtAuthenticationConverter(
                                                                                new ReactiveJwtAuthenticationConverterAdapter(
                                                                                                jwtConverter))))
                                .build();
        }
}
