package com.taller2.microservices.review.dto;

import java.util.List;

public record AssignedQuestionResponseDTO(
        int asignacionId,
        int preguntaId,
        String nombre,
        String texto,
        String contexto,
        List<String> opciones,
        int respuestaCorrecta,
        String justificacion,
        String bibliografia,
        String competencia,
        String tema,
        String subtema,
        String nivelDificultad,
        String estadoPregunta,
        String colorHex,
        String estadoAsignacion,
        String observaciones
) {
    public AssignedQuestionResponseDTO {
        opciones = opciones == null ? List.of()
                : java.util.Collections.unmodifiableList(new java.util.ArrayList<>(opciones));
    }
}
