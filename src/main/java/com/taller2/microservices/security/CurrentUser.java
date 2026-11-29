package com.taller2.microservices.security;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

public final class CurrentUser {
    private CurrentUser() {}

    public static Jwt jwt() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken jwtAuthentication) {
            return jwtAuthentication.getToken();
        }
        throw new AccessDeniedException("Se requiere una identidad JWT autenticada.");
    }

    public static int userId() {
        Object rawId = jwt().getClaims().get("user_id");
        if (rawId instanceof Number number && number.intValue() > 0) {
            return number.intValue();
        }
        if (rawId instanceof String value) {
            try {
                int id = Integer.parseInt(value);
                if (id > 0) {
                    return id;
                }
            } catch (NumberFormatException ignored) {
                // Report the missing or invalid required claim below.
            }
        }
        throw new AccessDeniedException("El JWT debe incluir el atributo numérico positivo 'user_id'.");
    }

    public static String email() {
        Jwt token = jwt();
        String email = token.getClaimAsString("email");
        if (email == null || email.isBlank()) {
            email = token.getClaimAsString("preferred_username");
        }
        if (email == null || email.isBlank()) {
            throw new AccessDeniedException("El JWT no incluye un correo o nombre de usuario.");
        }
        return email.trim().toLowerCase(java.util.Locale.ROOT);
    }

    public static boolean hasRole(String role) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_" + role));
    }
}
