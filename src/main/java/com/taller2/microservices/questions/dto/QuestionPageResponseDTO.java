package com.taller2.microservices.questions.dto;

import java.util.List;

public record QuestionPageResponseDTO(
        long totalElementos,
        int pagina,
        int tamanio,
        int totalPaginas,
        List<QuestionResponseDTO> preguntas
) {
    public QuestionPageResponseDTO {
        preguntas = List.copyOf(preguntas);
    }
}
