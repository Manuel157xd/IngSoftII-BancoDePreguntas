package com.taller2.negocio.model.state;

import com.taller2.negocio.model.Question;
import com.taller2.negocio.model.QuestionStatus;

public class UnderReviewState implements QuestionState {

    @Override
    public String getNombre() {
        return "En Revisión";
    }

    @Override
    public String getColorHex() {
        return "#17A2B8"; // Azul cian / informativo
    }

    @Override
    public QuestionStatus getStatusEnum() {
        return QuestionStatus.EN_REVISION;
    }

    @Override
    public boolean permiteEdicion() {
        return false;
    }

    @Override
    public void enviarARevision(Question question) {
        throw new IllegalStateException("La pregunta ya se encuentra en proceso de revisión.");
    }

    @Override
    public void asignarRevisores(Question question, String revisor) {
        throw new IllegalStateException("Solo se pueden asignar revisores a una pregunta pendiente de revisión.");
    }

    @Override
    public void aprobar(Question question, String observacion) {
        guardarObservacion(question, observacion, "Aprobación");
        question.setEstado(QuestionStatus.APROBADA);
    }

    @Override
    public void rechazar(Question question, String observacion) {
        guardarObservacion(question, observacion, "Rechazo");
        question.setEstado(QuestionStatus.RECHAZADA);
    }

    private void guardarObservacion(Question question, String observacion, String decision) {
        if (observacion != null && !observacion.isBlank()) {
            String justification = question.getJustificacion() == null ? "" : question.getJustificacion();
            question.setJustificacion(justification + " [Obs. " + decision + ": " + observacion + "]");
        }
    }
}
