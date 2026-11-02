package com.taller2.microservices.identity.dto;

public record RegisterRequestDTO(String nombre, String correo, String password, String rol, String estado) {
}
