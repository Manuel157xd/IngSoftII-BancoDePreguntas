package com.taller2.microservices.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KeycloakSecurityConfigurationTest {
    @Test
    void mapsRealmAndClientRolesToSpringAuthorities() {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .claim("realm_access", Map.of("roles", List.of("AUTOR_PREGUNTAS", "offline_access")))
                .claim("resource_access", Map.of(
                        "banco-api", Map.of("roles", List.of("REVISOR"))
                ))
                .build();

        var authorities = new KeycloakSecurityConfiguration()
                .jwtAuthenticationConverter()
                .convert(jwt)
                .getAuthorities()
                .stream()
                .map(authority -> authority.getAuthority())
                .toList();

        assertTrue(authorities.contains("ROLE_AUTOR_PREGUNTAS"));
        assertTrue(authorities.contains("ROLE_REVISOR"));
        assertFalse(authorities.contains("ROLE_offline_access"));
    }
}
