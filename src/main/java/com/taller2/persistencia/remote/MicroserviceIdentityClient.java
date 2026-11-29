package com.taller2.persistencia.remote;

import com.taller2.negocio.model.EstadoUsuario;
import com.taller2.negocio.model.Rol;
import com.taller2.negocio.model.Usuario;
import com.taller2.persistencia.repository.UsuarioRepository;
import com.taller2.seguridad.CredentialAuthenticator;
import com.taller2.seguridad.AccessTokenProvider;
import com.taller2.seguridad.BearerTokenInterceptor;
import com.taller2.seguridad.KeycloakClientSettings;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class MicroserviceIdentityClient implements UsuarioRepository, CredentialAuthenticator {

    private static final ParameterizedTypeReference<Map<String, Object>> MAP_TYPE =
            new ParameterizedTypeReference<>() {};
    private static final ParameterizedTypeReference<List<Map<String, Object>>> LIST_TYPE =
            new ParameterizedTypeReference<>() {};
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private final RestClient client;
    private final RestClient keycloakClient;
    private final KeycloakClientSettings keycloakSettings;
    private final AccessTokenProvider tokenProvider;

    public MicroserviceIdentityClient(String baseUrl) {
        this(baseUrl, new AccessTokenProvider(), KeycloakClientSettings.fromEnvironment());
    }

    public MicroserviceIdentityClient(
            String baseUrl,
            AccessTokenProvider tokenProvider,
            KeycloakClientSettings keycloakSettings
    ) {
        this.tokenProvider = tokenProvider;
        this.keycloakSettings = keycloakSettings;
        this.client = RestClient.builder()
                .baseUrl(baseUrl)
                .requestInterceptor(new BearerTokenInterceptor(tokenProvider))
                .build();
        this.keycloakClient = RestClient.builder().build();
    }

    @Override
    public void guardar(Usuario user) {
        withErrorHandling(() -> client.post()
                .uri("/api/auth/register")
                .body(Map.of(
                        "nombre", user.getNombreCompleto(),
                        "correo", user.getLogin(),
                        "password", user.getPasswordHash(),
                        "rol", user.getRol().name(),
                        "estado", user.getEstado().name()
                ))
                .retrieve()
                .toBodilessEntity());
    }

    @Override
    public Optional<Usuario> buscarPorLogin(String login) {
        return listarTodos().stream()
                .filter(user -> user.getLogin().equalsIgnoreCase(login))
                .findFirst();
    }

    @Override
    public List<Usuario> listarTodos() {
        try {
            List<Map<String, Object>> response = client.get()
                    .uri("/api/auth/users")
                    .retrieve()
                    .body(LIST_TYPE);
            if (response == null) {
                throw new RemoteServiceException("Identidad devolvió una respuesta vacía.", null);
            }
            return response.stream().map(MicroserviceIdentityClient::toUser).toList();
        } catch (RestClientResponseException exception) {
            throw serviceError("Identidad", exception);
        } catch (RuntimeException exception) {
            if (exception instanceof RemoteServiceException) {
                throw exception;
            }
            throw unavailable(exception);
        }
    }

    @Override
    public List<Usuario> listarRevisores() {
        try {
            List<Map<String, Object>> response = client.get()
                    .uri("/api/auth/users/reviewers")
                    .retrieve()
                    .body(LIST_TYPE);
            if (response == null) {
                throw new RemoteServiceException("Identidad devolvió una respuesta vacía.", null);
            }
            return response.stream()
                    .map(MicroserviceIdentityClient::toReviewer)
                    .toList();
        } catch (RestClientResponseException exception) {
            throw serviceError("Identidad", exception);
        } catch (RuntimeException exception) {
            if (exception instanceof RemoteServiceException) {
                throw exception;
            }
            throw unavailable(exception);
        }
    }

    @Override
    public boolean existePorLogin(String login) {
        return buscarPorLogin(login).isPresent();
    }

    @Override
    public void actualizar(Usuario user) {
        withErrorHandling(() -> client.put()
                .uri("/api/auth/users/{id}", user.getId())
                .body(Map.of(
                        "nombre", user.getNombreCompleto(),
                        "rol", user.getRol().name(),
                        "estado", user.getEstado().name()
                ))
                .retrieve()
                .toBodilessEntity());
    }

    @Override
    public void eliminar(int id) {
        withErrorHandling(() -> client.delete()
                .uri("/api/auth/users/{id}", id)
                .retrieve()
                .toBodilessEntity());
    }

    @Override
    public Usuario autenticar(String login, String password) {
        tokenProvider.clear();
        if (login == null || login.isBlank() || password == null || password.isBlank()) {
            throw new IllegalArgumentException("El correo y la contraseña son obligatorios.");
        }
        try {
            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("grant_type", "password");
            form.add("client_id", keycloakSettings.clientId());
            form.add("username", login);
            form.add("password", password);
            if (keycloakSettings.clientSecret() != null && !keycloakSettings.clientSecret().isBlank()) {
                form.add("client_secret", keycloakSettings.clientSecret());
            }

            Map<String, Object> response = keycloakClient.post()
                    .uri(keycloakSettings.tokenUrl())
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(MAP_TYPE);
            if (response == null) {
                throw new RemoteServiceException("Keycloak devolvió una respuesta vacía al autenticar.", null);
            }
            String accessToken = requiredText(response, "access_token");
            JsonNode claims = decodeClaims(accessToken);
            int userId = requiredClaimInteger(claims, "user_id");
            String email = firstTextClaim(claims, "email", "preferred_username");
            String name = firstTextClaim(claims, "name", "preferred_username", "email");
            Rol role = claimRole(claims);
            tokenProvider.set(accessToken);
            return new Usuario(
                    userId,
                    email,
                    name,
                    role,
                    EstadoUsuario.ACTIVO,
                    null
            );
        } catch (HttpClientErrorException.Unauthorized exception) {
            throw new IllegalArgumentException("Usuario o contraseña incorrectos.", exception);
        } catch (HttpClientErrorException exception) {
            if (exception.getStatusCode().is4xxClientError()) {
                throw new IllegalArgumentException("Usuario o contraseña incorrectos.", exception);
            }
            throw serviceError("Keycloak", exception);
        } catch (RestClientResponseException exception) {
            throw serviceError("Keycloak", exception);
        } catch (RuntimeException exception) {
            tokenProvider.clear();
            if (exception instanceof IllegalArgumentException || exception instanceof RemoteServiceException) {
                throw exception;
            }
            throw new RemoteServiceException("No se pudo autenticar con Keycloak.", exception);
        }
    }

    @Override
    public void cerrarSesion() {
        tokenProvider.clear();
    }

    private static JsonNode decodeClaims(String token) {
        try {
            String[] parts = token.split("\\.");
            if (parts.length != 3) {
                throw new RemoteServiceException("Keycloak devolvió un access token inválido.", null);
            }
            byte[] payload = Base64.getUrlDecoder().decode(parts[1]);
            return OBJECT_MAPPER.readTree(new String(payload, StandardCharsets.UTF_8));
        } catch (RemoteServiceException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new RemoteServiceException("No se pudieron leer los datos del access token de Keycloak.", exception);
        }
    }

    private static int requiredClaimInteger(JsonNode claims, String field) {
        JsonNode value = claims.get(field);
        if (value == null || !value.canConvertToInt() || value.intValue() <= 0) {
            throw new RemoteServiceException(
                    "El token de Keycloak debe incluir el atributo numérico positivo '" + field + "'.", null
            );
        }
        return value.intValue();
    }

    private static String firstTextClaim(JsonNode claims, String... fields) {
        for (String field : fields) {
            JsonNode value = claims.get(field);
            if (value != null && value.isTextual() && !value.asText().isBlank()) {
                return value.asText();
            }
        }
        throw new RemoteServiceException("El token de Keycloak no incluye una identidad de usuario válida.", null);
    }

    private static Rol claimRole(JsonNode claims) {
        JsonNode roles = claims.path("realm_access").path("roles");
        if (roles.isArray()) {
            for (JsonNode role : roles) {
                if (role.isTextual()) {
                    try {
                        Rol mapped = Rol.valueOf(role.asText());
                        if (mapped == Rol.ADMINISTRADOR || mapped == Rol.AUTOR_PREGUNTAS
                                || mapped == Rol.REVISOR) {
                            return mapped;
                        }
                    } catch (IllegalArgumentException ignored) {
                        // Other realm roles are not application roles.
                    }
                }
            }
        }
        throw new RemoteServiceException(
                "El token de Keycloak debe incluir un rol de aplicación: ADMINISTRADOR, AUTOR_PREGUNTAS o REVISOR.",
                null
        );
    }

    private static Usuario toUser(Map<String, Object> response) {
        return new Usuario(
                requiredInteger(response, "id"),
                requiredText(response, "login"),
                requiredText(response, "nombreCompleto"),
                Rol.valueOf(requiredText(response, "rol")),
                EstadoUsuario.valueOf(requiredText(response, "estado")),
                null
        );
    }

    private static Usuario toReviewer(Map<String, Object> response) {
        return new Usuario(
                requiredInteger(response, "id"),
                requiredText(response, "correo"),
                requiredText(response, "nombre"),
                Rol.REVISOR,
                EstadoUsuario.ACTIVO,
                null
        );
    }

    private static int requiredInteger(Map<String, Object> values, String field) {
        Object value = values.get(field);
        if (!(value instanceof Number number)) {
            throw new RemoteServiceException("Identidad devolvió inválido el campo " + field + ".", null);
        }
        return number.intValue();
    }

    private static String requiredText(Map<String, Object> values, String field) {
        Object value = values.get(field);
        if (!(value instanceof String text) || text.isBlank()) {
            throw new RemoteServiceException("Identidad devolvió inválido el campo " + field + ".", null);
        }
        return text;
    }

    private static void withErrorHandling(Runnable operation) {
        try {
            operation.run();
        } catch (RestClientResponseException exception) {
            throw serviceError("Identidad", exception);
        } catch (RuntimeException exception) {
            if (exception instanceof RemoteServiceException) {
                throw exception;
            }
            throw unavailable(exception);
        }
    }

    private static RemoteServiceException serviceError(String service, RestClientResponseException exception) {
        return new RemoteServiceException(
                service + " rechazó la solicitud (" + exception.getStatusCode().value() + "): "
                        + exception.getResponseBodyAsString(),
                exception
        );
    }

    private static RemoteServiceException unavailable(Throwable exception) {
        return new RemoteServiceException("No se pudo conectar con el servicio de Identidad.", exception);
    }
}
