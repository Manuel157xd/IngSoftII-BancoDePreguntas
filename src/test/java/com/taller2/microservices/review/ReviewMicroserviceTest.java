package com.taller2.microservices.review;

import com.taller2.microservices.events.DomainEventBus;
import com.taller2.microservices.questions.repository.QuestionMicroserviceRepository;
import com.taller2.microservices.questionclient.LocalQuestionServiceClient;
import com.taller2.microservices.review.controller.ReviewRestController;
import com.taller2.microservices.review.repository.ReviewMicroserviceRepository;
import com.taller2.negocio.model.Question;
import com.taller2.negocio.model.QuestionStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ReviewMicroserviceTest {

    private ReviewMicroserviceRepository reviewRepo;
    private QuestionMicroserviceRepository questionRepo;
    private DomainEventBus eventBus;
    private ReviewRestController controller;

    @BeforeEach
    void setUp() {
        new File("test_reviews.db").delete();
        new File("test_questions.db").delete();

        reviewRepo = new ReviewMicroserviceRepository("jdbc:sqlite:test_reviews.db");
        questionRepo = new QuestionMicroserviceRepository("jdbc:sqlite:test_questions.db");
        eventBus = new DomainEventBus();
        controller = new ReviewRestController(
                reviewRepo, new LocalQuestionServiceClient(questionRepo), eventBus
        );
        authenticate("revisor1@unicauca.edu.co", 10, "REVISOR");
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testAsignacionValidaDeUnoATresRevisoresHU4() {
        // Crear una pregunta en estado PENDIENTE_REVISION
        Question q = Question.builder()
                .conNombre("Pregunta de Prueba")
                .conTexto("Texto")
                .conContexto("Contexto")
                .conOpciones(List.of("A", "B", "C", "D"))
                .conRespuestaCorrecta(0)
                .conEstado(QuestionStatus.PENDIENTE_REVISION)
                .build();
        Question guardada = questionRepo.save(q);

        // HU4: Asignar 2 revisores (entre 1 y 3 permitido)
        ResponseEntity<?> resp = controller.assignReviewers(
                new ReviewRestController.AssignReviewersDTO(guardada.getId(), List.of("revisor1@unicauca.edu.co", "revisor2@unicauca.edu.co"))
        );

        assertEquals(200, resp.getStatusCode().value());

        // Verificar que el estado cambió a EN_REVISION y su color es #17A2B8
        Question actualizada = questionRepo.findById(guardada.getId()).orElseThrow();
        assertEquals(QuestionStatus.EN_REVISION, actualizada.getEstado());
        assertEquals("#17A2B8", actualizada.getColorHex());
    }

    @Test
    void testAsignacionInvalidaMasDeTresRevisoresRechazadaHU4() {
        Question q = Question.builder()
                .conNombre("Pregunta")
                .conTexto("Texto")
                .conContexto("Contexto")
                .conOpciones(List.of("A", "B", "C", "D"))
                .conRespuestaCorrecta(0)
                .conEstado(QuestionStatus.PENDIENTE_REVISION)
                .build();
        Question guardada = questionRepo.save(q);

        // Intentar asignar 4 revisores (debe fallar)
        ResponseEntity<?> resp = controller.assignReviewers(
                new ReviewRestController.AssignReviewersDTO(guardada.getId(), List.of("r1@u.co", "r2@u.co", "r3@u.co", "r4@u.co"))
        );

        assertEquals(400, resp.getStatusCode().value());
    }

    @Test
    void testEvaluacionAprobacionHU5() {
        Question q = Question.builder()
                .conNombre("Pregunta Calificable")
                .conTexto("Texto")
                .conContexto("Contexto")
                .conOpciones(List.of("A", "B", "C", "D"))
                .conRespuestaCorrecta(0)
                .conEstado(QuestionStatus.EN_REVISION)
                .conAutorId(10)
                .build();
        Question guardada = questionRepo.save(q);
        reviewRepo.createAssignment(guardada.getId(), "revisor1@unicauca.edu.co");

        ResponseEntity<?> resp = controller.evaluateQuestion(
                new ReviewRestController.EvaluateQuestionDTO(guardada.getId(), "revisor1@unicauca.edu.co", "APROBADA", "Excelente redacción.")
        );

        assertEquals(200, resp.getStatusCode().value());

        Question evaluada = questionRepo.findById(guardada.getId()).orElseThrow();
        assertEquals(QuestionStatus.APROBADA, evaluada.getEstado());
        assertEquals("#28A745", evaluada.getColorHex());

        authenticate("autor@unicauca.edu.co", 10, "AUTOR_PREGUNTAS");
        ResponseEntity<?> historyResponse = controller.getQuestionHistory(guardada.getId());
        assertEquals(200, historyResponse.getStatusCode().value());
        assertInstanceOf(List.class, historyResponse.getBody());
        List<ReviewMicroserviceRepository.ReviewHistory> history =
                reviewRepo.findHistoryByPreguntaId(guardada.getId());
        assertEquals(1, history.size());
        assertEquals("revisor1@unicauca.edu.co", history.get(0).revisorEmail());
        assertEquals("APROBADA", history.get(0).decision());
        assertEquals("Excelente redacción.", history.get(0).observaciones());
    }

    @Test
    void rechazoDejaLaPreguntaEnBorradorYConservaElResultadoEnElHistorial() {
        Question question = Question.builder()
                .conNombre("Pregunta para corregir")
                .conTexto("Texto")
                .conContexto("Contexto")
                .conOpciones(List.of("A", "B", "C", "D"))
                .conRespuestaCorrecta(0)
                .conEstado(QuestionStatus.EN_REVISION)
                .conAutorId(10)
                .build();
        Question saved = questionRepo.save(question);
        reviewRepo.createAssignment(saved.getId(), "revisor1@unicauca.edu.co");

        ResponseEntity<?> response = controller.evaluateQuestion(
                new ReviewRestController.EvaluateQuestionDTO(
                        saved.getId(), "revisor1@unicauca.edu.co",
                        "RECHAZADA", "Ajustar el contexto."
                )
        );

        assertEquals(200, response.getStatusCode().value());
        Question updated = questionRepo.findById(saved.getId()).orElseThrow();
        assertEquals(QuestionStatus.BORRADOR, updated.getEstado());
        assertTrue(updated.getStateObject().permiteEdicion());

        List<ReviewMicroserviceRepository.ReviewHistory> history =
                reviewRepo.findHistoryByPreguntaId(saved.getId());
        assertEquals(1, history.size());
        assertEquals("RECHAZADA", history.get(0).decision());
        assertEquals("Ajustar el contexto.", history.get(0).observaciones());
    }

    @Test
    void lasEvaluacionesPosterioresNoSobrescribenElHistorial() {
        Question question = Question.builder()
                .conNombre("Pregunta con varias revisiones")
                .conTexto("Enunciado")
                .conContexto("Contexto")
                .conOpciones(List.of("A", "B", "C", "D"))
                .conRespuestaCorrecta(0)
                .conEstado(QuestionStatus.EN_REVISION)
                .conAutorId(10)
                .build();
        Question saved = questionRepo.save(question);
        reviewRepo.createAssignment(saved.getId(), "revisor1@unicauca.edu.co");

        reviewRepo.recordEvaluation(saved.getId(), "revisor1@unicauca.edu.co",
                "RECHAZADA", "Ajustar el contexto.");
        reviewRepo.recordEvaluation(saved.getId(), "revisor1@unicauca.edu.co",
                "APROBADA", "La versión corregida cumple los criterios.");

        List<ReviewMicroserviceRepository.ReviewHistory> history =
                reviewRepo.findHistoryByPreguntaId(saved.getId());
        assertEquals(2, history.size());
        assertEquals("RECHAZADA", history.get(0).decision());
        assertEquals("Ajustar el contexto.", history.get(0).observaciones());
        assertEquals("APROBADA", history.get(1).decision());
        assertEquals("La versión corregida cumple los criterios.", history.get(1).observaciones());
    }

    @Test
    void migraAlHistorialLasEvaluacionesExistentesSinDuplicarlas() throws Exception {
        String databaseFile = "test_legacy_reviews.db";
        Files.deleteIfExists(Path.of(databaseFile));
        String databaseUrl = "jdbc:sqlite:" + databaseFile;
        try (Connection connection = DriverManager.getConnection(databaseUrl);
             Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE asignaciones_revision (
                        id INTEGER PRIMARY KEY,
                        pregunta_id INTEGER NOT NULL,
                        revisor_email TEXT NOT NULL,
                        fecha_asignacion TEXT NOT NULL,
                        estado TEXT NOT NULL,
                        calificacion INTEGER,
                        observaciones TEXT,
                        fecha_evaluacion TEXT
                    )
                    """);
            statement.execute("""
                    INSERT INTO asignaciones_revision
                        (id, pregunta_id, revisor_email, fecha_asignacion, estado, observaciones, fecha_evaluacion)
                    VALUES
                        (7, 23, 'revisor@unicauca.edu.co', '2026-01-01T10:00:00',
                         'RECHAZADA', 'La justificación requiere precisión.', '2026-01-02T10:00:00')
                    """);
        }

        try {
            ReviewMicroserviceRepository migrated = new ReviewMicroserviceRepository(databaseUrl);
            assertEquals(1, migrated.findHistoryByPreguntaId(23).size());

            ReviewMicroserviceRepository restarted = new ReviewMicroserviceRepository(databaseUrl);
            List<ReviewMicroserviceRepository.ReviewHistory> history =
                    restarted.findHistoryByPreguntaId(23);
            assertEquals(1, history.size());
            assertEquals("RECHAZADA", history.get(0).decision());
            assertEquals("La justificación requiere precisión.", history.get(0).observaciones());
        } finally {
            Files.deleteIfExists(Path.of(databaseFile));
        }
    }

    @Test
    void testRevisorSinAsignacionNoPuedeEvaluar() {
        Question q = Question.builder()
                .conNombre("Pregunta protegida")
                .conTexto("Texto")
                .conContexto("Contexto")
                .conOpciones(List.of("A", "B", "C", "D"))
                .conRespuestaCorrecta(0)
                .conEstado(QuestionStatus.EN_REVISION)
                .build();
        Question guardada = questionRepo.save(q);

        ResponseEntity<?> response = controller.evaluateQuestion(
                new ReviewRestController.EvaluateQuestionDTO(
                        guardada.getId(), "revisor-no-asignado@unicauca.edu.co",
                        "APROBADA", "Evaluación no autorizada."
                )
        );

        assertEquals(403, response.getStatusCode().value());
        assertEquals(
                QuestionStatus.EN_REVISION,
                questionRepo.findById(guardada.getId()).orElseThrow().getEstado()
        );
    }

    private static void authenticate(String email, int userId, String role) {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .subject(email)
                .claim("email", email)
                .claim("user_id", userId)
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(
                jwt, List.of(new SimpleGrantedAuthority("ROLE_" + role))
        ));
    }
}
