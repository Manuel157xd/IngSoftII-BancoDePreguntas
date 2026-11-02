package com.taller2.microservices.identity.dto;

public record LoginResponseDTO(int id, String nombre, String correo, String rol, String token) {
}
