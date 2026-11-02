package com.taller2.microservices.questions.dto;

public record EvaluateQuestionRequestDTO(String reviewerEmail, String decision, String observation) {
}
