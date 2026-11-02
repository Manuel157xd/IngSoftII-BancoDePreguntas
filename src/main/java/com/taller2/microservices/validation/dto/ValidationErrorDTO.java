package com.taller2.microservices.validation.dto;

public record ValidationErrorDTO(String field, String message, String severity) {
}
