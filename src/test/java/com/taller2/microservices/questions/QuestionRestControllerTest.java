package com.taller2.microservices.questions;

import com.taller2.microservices.events.DomainEventBus;
import com.taller2.microservices.questions.controller.QuestionRestController;
import com.taller2.microservices.questions.repository.QuestionMicroserviceRepository;
import com.taller2.microservices.validation.facade.StructuralValidationFacade;
import com.taller2.negocio.model.Question;
import com.taller2.negocio.model.QuestionStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class QuestionRestControllerTest {

    private static final Path DATABASE = Path.of("test_question_restore.db");

    private QuestionMicroserviceRepository repository;
    private QuestionRestController controller;

    @BeforeEach
    void setUp() throws Exception {
        Files.deleteIfExists(DATABASE);
        repository = new QuestionMicroserviceRepository("jdbc:sqlite:" + DATABASE);
        controller = new QuestionRestController(
                repository, new StructuralValidationFacade(), new DomainEventBus()
        );
        authenticate(10, "AUTOR_PREGUNTAS");
    }

    @AfterEach
    void cleanUp() throws Exception {
        SecurityContextHolder.clearContext();
        Files.deleteIfExists(DATABASE);
    }

    @Test
    void autorPuedeRestaurarPreguntaRechazadaABorrador() {
        Question rejected = Question.builder()
                .conNombre("Pregunta rechazada")
                .conTexto("Enunciado de prueba")
                .conOpciones(List.of("A", "B", "C", "D"))
                .conRespuestaCorrecta(0)
                .conEstado(QuestionStatus.RECHAZADA)
                .conAutorId(10)
                .build();
        Question saved = repository.save(rejected);

        var response = controller.restoreRejectedQuestionToDraft(saved.getId());

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(
                QuestionStatus.BORRADOR,
                repository.findById(saved.getId()).orElseThrow().getEstado()
        );
        assertEquals(
                QuestionStatus.BORRADOR.name(),
                ((Map<?, ?>) response.getBody()).get("estado")
        );
    }

    private static void authenticate(int userId, String role) {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .subject("autor@example.edu")
                .claim("email", "autor@example.edu")
                .claim("user_id", userId)
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(
                jwt, List.of(new SimpleGrantedAuthority("ROLE_" + role))
        ));
    }
}
