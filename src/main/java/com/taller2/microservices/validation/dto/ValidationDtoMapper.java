package com.taller2.microservices.validation.dto;

import com.taller2.microservices.validation.model.ValidationRequest;
import com.taller2.microservices.validation.model.ValidationResult;

public final class ValidationDtoMapper {

    private ValidationDtoMapper() {
    }

    public static ValidationRequest toModel(ValidationRequestDTO dto) {
        return new ValidationRequest(
                dto.nombre(), dto.enunciado(), dto.contexto(), dto.opciones(),
                dto.respuestaCorrecta(), dto.justificacion(), dto.bibliografia(),
                dto.competencia(), dto.tema(), dto.subtema(), dto.nivelDificultad()
        );
    }

    public static ValidationResponseDTO toResponse(ValidationResult result) {
        return new ValidationResponseDTO(
                result.valid(),
                result.errors().stream()
                        .map(error -> new ValidationErrorDTO(
                                error.field(), error.message(), error.severity()
                        ))
                        .toList()
        );
    }
}
