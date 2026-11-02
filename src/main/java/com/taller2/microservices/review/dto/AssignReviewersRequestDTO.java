package com.taller2.microservices.review.dto;

import java.util.List;

public record AssignReviewersRequestDTO(int preguntaId, List<String> revisoresEmails) {
}
