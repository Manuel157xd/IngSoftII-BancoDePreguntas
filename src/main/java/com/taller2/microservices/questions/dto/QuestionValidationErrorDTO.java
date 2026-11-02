package com.taller2.microservices.questions.dto;

import com.taller2.microservices.validation.dto.ValidationErrorDTO;

import java.util.List;

public record QuestionValidationErrorDTO(String error, List<ValidationErrorDTO> detalles) {
    public QuestionValidationErrorDTO {
        detalles = List.copyOf(detalles);
    }
}
