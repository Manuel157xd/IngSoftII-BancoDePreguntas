package com.taller2.microservices.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class KeycloakSecurityConfiguration {

    @Bean
    JwtDecoder jwtDecoder(
            @Value("${security.keycloak.jwk-set-uri}") String jwkSetUri,
            @Value("${security.keycloak.issuer-uri}") String issuerUri
    ) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwkSetUri).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(issuerUri));
        return decoder;
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/questions").hasRole("AUTOR_PREGUNTAS")
                        .requestMatchers(HttpMethod.PATCH, "/api/questions/*/enviar-revision")
                        .hasRole("AUTOR_PREGUNTAS")
                        .requestMatchers(HttpMethod.PATCH, "/api/questions/*/restaurar-borrador")
                        .hasRole("AUTOR_PREGUNTAS")
                        .requestMatchers(HttpMethod.PUT, "/api/questions/*/reviewers").hasRole("ADMINISTRADOR")
                        .requestMatchers(HttpMethod.PUT, "/api/questions/*/evaluation").hasRole("REVISOR")
                        .requestMatchers(HttpMethod.DELETE, "/api/questions/**").hasRole("ADMINISTRADOR")
                        .requestMatchers(HttpMethod.GET, "/api/auth/users/reviewers").hasRole("ADMINISTRADOR")
                        .requestMatchers(HttpMethod.PUT, "/api/questions/*")
                        .hasRole("AUTOR_PREGUNTAS")
                        .requestMatchers(HttpMethod.POST, "/api/reviews/assign").hasRole("ADMINISTRADOR")
                        .requestMatchers(HttpMethod.GET, "/api/reviews/assigned/**").hasRole("REVISOR")
                        .requestMatchers(HttpMethod.POST, "/api/reviews/evaluate").hasRole("REVISOR")
                        .requestMatchers(HttpMethod.GET, "/api/reviews/questions/*/history")
                        .hasAnyRole("AUTOR_PREGUNTAS", "ADMINISTRADOR")
                        .requestMatchers("/api/auth/**").hasRole("ADMINISTRADOR")
                        .requestMatchers(HttpMethod.POST, "/api/notifications/events")
                        .hasAnyRole("AUTOR_PREGUNTAS", "REVISOR", "ADMINISTRADOR")
                        .anyRequest().authenticated()
                )
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
                );
        return http.build();
    }

    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(KeycloakSecurityConfiguration::authorities);
        return converter;
    }

    private static Collection<GrantedAuthority> authorities(Jwt jwt) {
        List<GrantedAuthority> authorities = new ArrayList<>();
        Object realmAccessValue = jwt.getClaims().get("realm_access");
        if (realmAccessValue instanceof Map<?, ?> realmAccess) {
            addRoles(authorities, realmAccess.get("roles"));
        }

        Object resourceAccessValue = jwt.getClaims().get("resource_access");
        if (resourceAccessValue instanceof Map<?, ?> resourceAccess) {
            resourceAccess.values().forEach(clientAccess -> {
                if (clientAccess instanceof Map<?, ?> client) {
                    addRoles(authorities, client.get("roles"));
                }
            });
        }
        return authorities;
    }

    private static void addRoles(List<GrantedAuthority> authorities, Object rawRoles) {
        List<String> applicationRoles = List.of("ADMINISTRADOR", "AUTOR_PREGUNTAS", "REVISOR");
        if (rawRoles instanceof Collection<?> roles) {
            roles.stream()
                    .filter(String.class::isInstance)
                    .map(String.class::cast)
                    .map(String::trim)
                    .filter(applicationRoles::contains)
                    .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                    .forEach(authorities::add);
        }
    }
}
