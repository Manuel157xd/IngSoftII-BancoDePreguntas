package com.taller2.microservices.validation.dto;

import java.util.List;

public record ValidationResponseDTO(boolean valid, List<ValidationErrorDTO> errors) {
    public ValidationResponseDTO {
        errors = List.copyOf(errors);
    }
}
