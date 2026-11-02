package com.taller2.microservices.identity.dto;

public record UserResponseDTO(int id, String login, String nombreCompleto, String rol, String estado) {
}
