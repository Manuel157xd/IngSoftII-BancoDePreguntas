package com.taller2.microservices.questions.dto;

import java.util.List;

public record UpdateQuestionRequestDTO(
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
        String estado,
        String revisorAsignado,
        Integer autorId
) {
}
