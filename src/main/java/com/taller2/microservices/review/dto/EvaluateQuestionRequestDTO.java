package com.taller2.microservices.review.dto;

public record EvaluateQuestionRequestDTO(
        int preguntaId,
        String revisorEmail,
        String decision,
        String observaciones
) {
}
