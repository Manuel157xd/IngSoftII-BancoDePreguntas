package com.taller2.microservices.questions.dto;

import com.taller2.negocio.model.Question;

public final class QuestionDtoMapper {

    private QuestionDtoMapper() {
    }

    public static QuestionResponseDTO toResponse(Question question) {
        return new QuestionResponseDTO(
                question.getId(),
                question.getNombre(),
                question.getTexto(),
                question.getOpciones(),
                question.getRespuestaCorrecta(),
                question.getEstado().name(),
                question.getStateObject().getNombre(),
                question.getColorHex(),
                question.getStateObject().permiteEdicion(),
                question.getContexto(),
                question.getJustificacion(),
                question.getBibliografia(),
                question.getCompetencia(),
                question.getTema(),
                question.getSubtema(),
                question.getNivelDificultad(),
                question.getRevisorAsignado(),
                question.getAutorId()
        );
    }
}
