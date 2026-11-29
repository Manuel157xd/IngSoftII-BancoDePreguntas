package com.taller2.persistencia.remote;

import com.sun.net.httpserver.HttpServer;
import com.taller2.negocio.model.Rol;
import com.taller2.seguridad.AccessTokenProvider;
import com.taller2.seguridad.KeycloakClientSettings;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MicroserviceIdentityClientTest {
    @Test
    void listsActiveReviewersUsingTheAuthenticatedIdentityEndpoint() throws Exception {
        AtomicReference<String> authorization = new AtomicReference<>();
        HttpServer identity = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        identity.createContext("/api/auth/users/reviewers", exchange -> {
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            byte[] response = """
                    [{"id":3,"nombre":"Reviewer One","correo":"reviewer@example.edu"}]
                    """.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            try (var output = exchange.getResponseBody()) {
                output.write(response);
            }
        });
        identity.start();

        try {
            AccessTokenProvider tokenProvider = new AccessTokenProvider();
            tokenProvider.set("signed-access-token");
            MicroserviceIdentityClient client = new MicroserviceIdentityClient(
                    "http://127.0.0.1:" + identity.getAddress().getPort(),
                    tokenProvider,
                    new KeycloakClientSettings("http://127.0.0.1:1/token", "desktop-client", "")
            );

            var reviewers = client.listarRevisores();

            assertEquals(1, reviewers.size());
            assertEquals(3, reviewers.get(0).getId());
            assertEquals("reviewer@example.edu", reviewers.get(0).getLogin());
            assertEquals("Reviewer One", reviewers.get(0).getNombreCompleto());
            assertEquals(Rol.REVISOR, reviewers.get(0).getRol());
            assertEquals("Bearer signed-access-token", authorization.get());
        } finally {
            identity.stop(0);
        }
    }

    @Test
    void authenticatesAgainstKeycloakAndStoresTheAccessToken() throws Exception {
        String jwt = createJwt("""
                {
                  "user_id": 25,
                  "email": "author@example.edu",
                  "name": "Question Author",
                  "realm_access": {"roles": ["AUTOR_PREGUNTAS"]}
                }
                """);
        AtomicReference<String> requestBody = new AtomicReference<>();
        HttpServer keycloak = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        keycloak.createContext("/token", exchange -> {
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] response = ("{\"access_token\":\"" + jwt + "\"}").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            try (var output = exchange.getResponseBody()) {
                output.write(response);
            }
        });
        keycloak.start();

        try {
            AccessTokenProvider tokenProvider = new AccessTokenProvider();
            KeycloakClientSettings settings = new KeycloakClientSettings(
                    "http://127.0.0.1:" + keycloak.getAddress().getPort() + "/token",
                    "desktop-client",
                    ""
            );
            MicroserviceIdentityClient client = new MicroserviceIdentityClient(
                    "http://127.0.0.1:1", tokenProvider, settings
            );

            var user = client.autenticar("author@example.edu", "provided-by-user");

            assertEquals(25, user.getId());
            assertEquals("author@example.edu", user.getLogin());
            assertEquals(Rol.AUTOR_PREGUNTAS, user.getRol());
            assertEquals(jwt, tokenProvider.get());
            assertTrue(requestBody.get().contains("grant_type=password"));
            assertTrue(requestBody.get().contains("client_id=desktop-client"));
            assertTrue(requestBody.get().contains("username=author%40example.edu"));
        } finally {
            keycloak.stop(0);
        }
    }

    private static String createJwt(String claimsJson) {
        String header = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"none\"}".getBytes(StandardCharsets.UTF_8));
        String claims = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(claimsJson.getBytes(StandardCharsets.UTF_8));
        return header + "." + claims + ".signature";
    }
}
