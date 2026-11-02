package com.taller2.microservices.notification.dto;

public record NotificationResponseDTO(
        int id,
        String subject,
        String body,
        String createdAt,
        boolean read
) {
}
