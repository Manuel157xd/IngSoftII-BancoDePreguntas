package com.taller2.seguridad;

public record KeycloakClientSettings(String tokenUrl, String clientId, String clientSecret) {
    public static KeycloakClientSettings fromEnvironment() {
        return new KeycloakClientSettings(
                setting("banco.keycloak.token-url", "KEYCLOAK_TOKEN_URL",
                        "http://localhost:8080/realms/banco-preguntas/protocol/openid-connect/token"),
                setting("banco.keycloak.client-id", "KEYCLOAK_CLIENT_ID", "banco-preguntas-desktop"),
                setting("banco.keycloak.client-secret", "KEYCLOAK_CLIENT_SECRET", "")
        );
    }

    private static String setting(String property, String environment, String fallback) {
        String configured = System.getProperty(property);
        if (configured == null || configured.isBlank()) {
            configured = System.getenv(environment);
        }
        return configured == null || configured.isBlank() ? fallback : configured;
    }
}
