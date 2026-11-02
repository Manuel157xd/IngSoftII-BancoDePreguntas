package com.taller2.microservices.review.dto;

public record EvaluationResponseDTO(
        String mensaje,
        int preguntaId,
        String nuevoEstado,
        String colorHex,
        String observaciones
) {
}
