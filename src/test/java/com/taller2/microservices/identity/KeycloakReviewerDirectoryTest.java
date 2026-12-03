package com.taller2.microservices.identity;

import com.sun.net.httpserver.HttpServer;
import com.taller2.negocio.model.Rol;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

class KeycloakReviewerDirectoryTest {
    @Test
    void explainsWhenKeycloakRejectsServiceClientCredentials() throws Exception {
        HttpServer keycloak = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        keycloak.createContext("/realms/banco-preguntas/protocol/openid-connect/token", exchange -> {
            byte[] response = "{\"error\":\"invalid_client\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(401, response.length);
            try (var output = exchange.getResponseBody()) {
                output.write(response);
            }
        });
        keycloak.start();

        try {
            KeycloakReviewerDirectory directory = new KeycloakReviewerDirectory(
                    RestClient.builder(),
                    "http://127.0.0.1:" + keycloak.getAddress().getPort(),
                    "banco-preguntas",
                    "reviewer-directory",
                    "not-a-real-secret"
            );

            IllegalStateException exception = assertThrows(
                    IllegalStateException.class, directory::listActiveReviewers
            );
            assertTrue(exception.getMessage().contains("Client secret vigente"));
            assertFalse(exception.getMessage().contains("not-a-real-secret"));
        } finally {
            keycloak.stop(0);
        }

    }

    @Test
    void listsAllEnabledRealmReviewersWithTheirRealEmailsAndUserIds() throws Exception {
        AtomicReference<String> authorization = new AtomicReference<>();
        AtomicReference<String> directoryPath = new AtomicReference<>();
        HttpServer keycloak = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        keycloak.createContext("/realms/banco-preguntas/protocol/openid-connect/token", exchange -> {
            byte[] response = "{\"access_token\":\"service-token\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            try (var output = exchange.getResponseBody()) {
                output.write(response);
            }
        });
        keycloak.createContext("/admin/realms/banco-preguntas/users", exchange -> {
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            directoryPath.set(exchange.getRequestURI().getPath());
            byte[] response = """
                    [
                      {"id":"kc-1","enabled":true,"email":"one@example.edu","firstName":"Reviewer","lastName":"One","attributes":{"user_id":["11"]}},
                      {"id":"kc-2","enabled":true,"email":"two@example.edu","username":"reviewer-two","attributes":{"user_id":["12"]}},
                      {"id":"kc-3","enabled":true,"email":"not-a-reviewer@example.edu","firstName":"Regular","lastName":"User","attributes":{"user_id":[13]}},
                      {"id":"kc-disabled","enabled":false,"email":"disabled@example.edu","attributes":{"user_id":["15"]}}
                    ]
                    """.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            try (var output = exchange.getResponseBody()) {
                output.write(response);
            }
        });
        keycloak.createContext(
                "/admin/realms/banco-preguntas/users/kc-1/role-mappings/realm/composite",
                exchange -> sendJson(exchange, "[{\"name\":\"REVISOR\"}]")
        );
        keycloak.createContext(
                "/admin/realms/banco-preguntas/users/kc-2/role-mappings/realm/composite",
                exchange -> sendJson(exchange, "[{\"name\":\"REVISOR\"}]")
        );
        keycloak.createContext(
                "/admin/realms/banco-preguntas/users/kc-3/role-mappings/realm/composite",
                exchange -> sendJson(exchange, "[{\"name\":\"AUTOR_PREGUNTAS\"}]")
        );
        keycloak.start();

        try {
            KeycloakReviewerDirectory directory = new KeycloakReviewerDirectory(
                    RestClient.builder(),
                    "http://127.0.0.1:" + keycloak.getAddress().getPort(),
                    "banco-preguntas",
                    "reviewer-directory",
                    "secret"
            );

            var reviewers = directory.listActiveReviewers();

            assertEquals(2, reviewers.size());
            assertEquals("one@example.edu", reviewers.getFirst().getLogin());
            assertEquals(11, reviewers.getFirst().getId());
            assertEquals("Reviewer One", reviewers.getFirst().getNombreCompleto());
            assertEquals(Rol.REVISOR, reviewers.getFirst().getRol());
            assertEquals("reviewer-two", reviewers.get(1).getNombreCompleto());
            assertEquals("Bearer service-token", authorization.get());
            assertEquals("/admin/realms/banco-preguntas/users", directoryPath.get());
            assertFalse(reviewers.stream().anyMatch(user -> user.getLogin().equals("disabled@example.edu")));
            assertFalse(reviewers.stream().anyMatch(user -> user.getLogin().equals("not-a-reviewer@example.edu")));
        } finally {
            keycloak.stop(0);
        }
    }

    private static void sendJson(com.sun.net.httpserver.HttpExchange exchange, String json)
            throws java.io.IOException {
        byte[] response = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, response.length);
        try (var output = exchange.getResponseBody()) {
            output.write(response);
        }
    }
}
