package com.taller2.microservices.questions.dto;

import java.util.List;

public record AssignReviewersRequestDTO(List<String> reviewerEmails) {
}
