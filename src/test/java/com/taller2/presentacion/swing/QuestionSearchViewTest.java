package com.taller2.presentacion.swing;

import com.taller2.negocio.model.Question;
import com.taller2.negocio.model.QuestionStatus;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class QuestionSearchViewTest {

    @Test
    void combinaFiltrosDeTextoCompetenciaTemaSubtemaDificultadYEstado() {
        Question match = question(1, "Fracciones", "Matemática", "Números", "Racionales",
                "Medio", QuestionStatus.PENDIENTE_REVISION);
        Question otherTopic = question(2, "Geometría", "Matemática", "Figuras", "Triángulos",
                "Medio", QuestionStatus.PENDIENTE_REVISION);
        Question otherStatus = question(3, "Fracciones avanzadas", "Matemática", "Números", "Racionales",
                "Alto", QuestionStatus.BORRADOR);

        List<Question> result = QuestionSearchView.filterQuestions(
                List.of(match, otherTopic, otherStatus),
                "fracciones", "matemática", "números", "racionales",
                "Medio", QuestionStatus.PENDIENTE_REVISION
        );

        assertEquals(List.of(match), result);
    }

    @Test
    void filtrosVaciosNoExcluyenResultados() {
        Question first = question(1, "Pregunta 1", "Ciencias", "Biología", "Célula",
                "Bajo", QuestionStatus.BORRADOR);
        Question second = question(2, "Pregunta 2", "Historia", "Colonia", "Independencia",
                "Alto", QuestionStatus.APROBADA);

        assertEquals(List.of(first, second),
                QuestionSearchView.filterQuestions(List.of(first, second), "", "", "", "", "Todas", null));
    }

    private static Question question(
            int id,
            String name,
            String competency,
            String topic,
            String subtopic,
            String difficulty,
            QuestionStatus status
    ) {
        return new Question(id, name, "Texto de pregunta", List.of("A", "B", "C", "D"), 0,
                status, "Contexto de pregunta", "Justificación", "Bibliografía",
                competency, topic, subtopic, difficulty, null);
    }
}
