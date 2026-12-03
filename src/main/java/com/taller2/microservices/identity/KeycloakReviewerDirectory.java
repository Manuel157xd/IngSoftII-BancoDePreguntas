package com.taller2.microservices.identity;

import com.fasterxml.jackson.databind.JsonNode;
import com.taller2.negocio.model.EstadoUsuario;
import com.taller2.negocio.model.Rol;
import com.taller2.negocio.model.Usuario;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Component
public class KeycloakReviewerDirectory {
    private static final int PAGE_SIZE = 100;
    private static final ParameterizedTypeReference<List<Map<String, Object>>> USERS_TYPE =
            new ParameterizedTypeReference<>() {};

    private final RestClient client;
    private final String realm;
    private final String clientId;
    private final String clientSecret;

    public KeycloakReviewerDirectory(
            RestClient.Builder builder,
            @Value("${KEYCLOAK_ADMIN_BASE_URL:http://localhost:8080}") String baseUrl,
            @Value("${KEYCLOAK_REALM:banco-preguntas}") String realm,
            @Value("${KEYCLOAK_DIRECTORY_CLIENT_ID:}") String clientId,
            @Value("${KEYCLOAK_DIRECTORY_CLIENT_SECRET:}") String clientSecret
    ) {
        this.client = builder.baseUrl(baseUrl).build();
        this.realm = realm;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
    }

    public List<Usuario> listActiveReviewers() {
        if (clientId.isBlank() || clientSecret.isBlank()) {
            throw new IllegalStateException(
                    "Configura KEYCLOAK_DIRECTORY_CLIENT_ID y KEYCLOAK_DIRECTORY_CLIENT_SECRET "
                            + "para consultar los revisores existentes en Keycloak."
            );
        }

        try {
            String accessToken = obtainServiceToken();
            List<Usuario> reviewers = new ArrayList<>();
            for (int first = 0; ; first += PAGE_SIZE) {
                List<Map<String, Object>> page = client.get()
                        .uri("/admin/realms/{realm}/users?first={first}&max={max}",
                                realm, first, PAGE_SIZE)
                        .headers(headers -> headers.setBearerAuth(accessToken))
                        .retrieve()
                        .body(USERS_TYPE);
                if (page == null || page.isEmpty()) {
                    break;
                }
                for (Map<String, Object> user : page) {
                    if (Boolean.TRUE.equals(user.get("enabled")) && hasReviewerRole(user, accessToken)) {
                        Usuario reviewer = toReviewer(user);
                        if (reviewer != null) {
                            reviewers.add(reviewer);
                        }
                    }
                }
                if (page.size() < PAGE_SIZE) {
                    break;
                }
            }
            return List.copyOf(reviewers);
        } catch (RestClientResponseException exception) {
            throw new IllegalStateException(
                    "Keycloak rechazó la consulta de revisores (HTTP "
                            + exception.getStatusCode().value()
                            + "). Verifica las credenciales del cliente de servicio y que tenga "
                            + "query-users y view-users en realm-management."
            );
        }
    }

    private String obtainServiceToken() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);

        JsonNode tokenResponse;
        try {
            tokenResponse = client.post()
                    .uri("/realms/{realm}/protocol/openid-connect/token", realm)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientResponseException exception) {
            throw new IllegalStateException(
                    "Keycloak rechazó las credenciales del cliente de servicio (HTTP "
                            + exception.getStatusCode().value()
                            + "). Confirma que reviewer-directory existe en el realm '" + realm
                            + "', que Client authentication y Service accounts roles están activos, "
                            + "y que KEYCLOAK_DIRECTORY_CLIENT_SECRET es el Client secret vigente."
            );
        }
        JsonNode token = tokenResponse == null ? null : tokenResponse.get("access_token");
        if (token == null || !token.isTextual() || token.asText().isBlank()) {
            throw new IllegalStateException("Keycloak no devolvió un token para consultar los revisores.");
        }
        return token.asText();
    }

    private boolean hasReviewerRole(Map<String, Object> user, String accessToken) {
        String keycloakUserId = text(user.get("id"));
        if (keycloakUserId.isBlank()) {
            throw new IllegalStateException("Keycloak devolvió un usuario sin identificador.");
        }
        List<Map<String, Object>> roles = client.get()
                .uri("/admin/realms/{realm}/users/{userId}/role-mappings/realm/composite",
                        realm, keycloakUserId)
                .headers(headers -> headers.setBearerAuth(accessToken))
                .retrieve()
                .body(USERS_TYPE);
        if (roles == null) {
            throw new IllegalStateException("Keycloak devolvió una lista de roles vacía o inválida.");
        }
        return roles.stream().anyMatch(role -> "REVISOR".equals(role.get("name")));
    }

    private Usuario toReviewer(Map<String, Object> user) {
        if (!Boolean.TRUE.equals(user.get("enabled"))) {
            return null;
        }
        String email = text(user.get("email"));
        if (email.isBlank()) {
            return null;
        }
        int userId = userId(user.get("attributes"));
        if (userId <= 0) {
            throw new IllegalStateException(
                    "El usuario revisor de Keycloak '" + email + "' no tiene un atributo user_id positivo."
            );
        }
        String name = (text(user.get("firstName")) + " " + text(user.get("lastName"))).trim();
        if (name.isBlank()) {
            name = text(user.get("username"));
        }
        if (name.isBlank()) {
            name = email;
        }
        return new Usuario(userId, email, name, Rol.REVISOR, EstadoUsuario.ACTIVO, null);
    }

    private static int userId(Object rawAttributes) {
        if (!(rawAttributes instanceof Map<?, ?> attributes)) {
            return 0;
        }
        Object rawId = attributes.get("user_id");
        if (rawId instanceof List<?> values && !values.isEmpty()) {
            rawId = values.getFirst();
        }
        if (rawId instanceof Number number) {
            long value = number.longValue();
            return value > 0 && value <= Integer.MAX_VALUE ? (int) value : 0;
        }
        if (rawId instanceof String value) {
            try {
                return Integer.parseInt(value);
            } catch (NumberFormatException ignored) {
                return 0;
            }
        }
        return 0;
    }

    private static String text(Object value) {
        return value instanceof String text ? text.trim() : "";
    }
}
