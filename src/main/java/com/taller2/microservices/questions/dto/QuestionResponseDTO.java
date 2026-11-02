package com.taller2.microservices.questions.dto;

import java.util.List;

public record QuestionResponseDTO(
        int id,
        String nombre,
        String texto,
        List<String> opciones,
        int respuestaCorrecta,
        String estado,
        String estadoNombre,
        String colorHex,
        boolean permiteEdicion,
        String contexto,
        String justificacion,
        String bibliografia,
        String competencia,
        String tema,
        String subtema,
        String nivelDificultad,
        String revisorAsignado,
        Integer autorId
) {
    public QuestionResponseDTO {
        opciones = opciones == null ? List.of()
                : java.util.Collections.unmodifiableList(new java.util.ArrayList<>(opciones));
    }
}
