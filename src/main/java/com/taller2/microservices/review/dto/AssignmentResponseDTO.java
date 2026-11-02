package com.taller2.microservices.review.dto;

import java.util.List;

public record AssignmentResponseDTO(
        String mensaje,
        int preguntaId,
        String nuevoEstado,
        String colorHex,
        List<String> revisores
) {
    public AssignmentResponseDTO {
        revisores = List.copyOf(revisores);
    }
}
