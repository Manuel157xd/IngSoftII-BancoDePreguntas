package com.taller2.negocio.service;

import java.beans.PropertyChangeListener;
import java.beans.PropertyChangeSupport;
import java.util.List;
import java.util.stream.Collectors;

import com.taller2.negocio.model.Question;
import com.taller2.negocio.model.QuestionStatus;
import com.taller2.negocio.model.Rol;
import com.taller2.negocio.model.Usuario;
import com.taller2.persistencia.repository.QuestionRepository;
import com.taller2.negocio.validation.QuestionPolicy;

public class QuestionService {
    public static final String STATUS_PROPERTY = "estado";

    private final QuestionRepository repository;
    private final QuestionPolicy questionPolicy;
    private final ReviewGateway reviewGateway;
    private final PropertyChangeSupport support = new PropertyChangeSupport(this);

    public QuestionService(QuestionRepository repository, QuestionPolicy questionPolicy) {
        this(repository, questionPolicy, null);
    }

    public QuestionService(
            QuestionRepository repository,
            QuestionPolicy questionPolicy,
            ReviewGateway reviewGateway
    ) {
        this.repository = repository;
        this.questionPolicy = questionPolicy;
        this.reviewGateway = reviewGateway;
    }

    public void addPropertyChangeListener(PropertyChangeListener listener) {
        support.addPropertyChangeListener(listener);
    }

    public void removePropertyChangeListener(PropertyChangeListener listener) {
        support.removePropertyChangeListener(listener);
    }

    public List<Question> listarTodas() { 
        return repository.listarTodas(); 
    }

    public List<Question> listarTodasPorAutor(int autorId) {
        validarAutorId(autorId);
        return repository.listarPorAutor(autorId);
    }

    public List<Question> listarPorEstado(QuestionStatus estado) {
        return repository.listarPorEstado(estado);
    }

    // --- MÉTODOS DE BÚSQUEDA Y FILTRADO ---
    public List<Question> buscarPorFiltro(String filtro) {
        return buscarPorFiltro(repository.listarTodas(), filtro);
    }

    public List<Question> buscarPorFiltroDeAutor(String filtro, int autorId) {
        validarAutorId(autorId);
        return buscarPorFiltro(repository.listarPorAutor(autorId), filtro);
    }

    private List<Question> buscarPorFiltro(List<Question> questions, String filtro) {
        if (filtro == null || filtro.isBlank()) {
            return questions;
        }

        String term = filtro.trim().toLowerCase();
        return questions.stream()
                .filter(q -> contieneTexto(q.getNombre(), term)
                          || contieneTexto(q.getTema(), term)
                          || contieneTexto(q.getCompetencia(), term)
                          || contieneTexto(q.getSubtema(), term)
                          || contieneTexto(q.getTexto(), term)
                          || contieneTexto(q.getContexto(), term))
                .collect(Collectors.toList());
    }

    public List<Question> listarPaginado(String filtro, int pagina, int tamano) {
        return paginar(buscarPorFiltro(filtro), pagina, tamano);
    }

    public List<Question> listarPaginadoPorAutor(String filtro, int autorId, int pagina, int tamano) {
        return paginar(buscarPorFiltroDeAutor(filtro, autorId), pagina, tamano);
    }

    private List<Question> paginar(List<Question> questions, int pagina, int tamano) {
        if (pagina < 0 || tamano <= 0) {
            throw new IllegalArgumentException("La página debe ser positiva y el tamaño mayor que cero.");
        }
        return questions.stream()
                .skip((long) pagina * tamano)
                .limit(tamano)
                .collect(Collectors.toList());
    }

    public int contarPorFiltro(String filtro) {
        return buscarPorFiltro(filtro).size();
    }

    public int contarPorAutor(String filtro, int autorId) {
        return buscarPorFiltroDeAutor(filtro, autorId).size();
    }

    public List<Question> listarPorAutorYEstado(int autorId, QuestionStatus estado) {
        validarAutorId(autorId);
        return repository.listarPorAutor(autorId).stream()
                .filter(question -> question.getEstado() == estado)
                .collect(Collectors.toList());
    }

    private boolean contieneTexto(String campo, String termino) {
        return campo != null && campo.toLowerCase().contains(termino);
    }

    // --- FIN MÉTODOS DE FILTRADO ---

    public Question buscarPorId(int id) {
        return repository.buscarPorId(id).orElse(null);
    }

    public void guardar(Question question, Usuario actor) {
        validarActor(actor);
        if (actor.getRol() != Rol.AUTOR_PREGUNTAS) {
            throw new IllegalArgumentException("Solo un autor puede crear preguntas.");
        }
        questionPolicy.validar(question);
        validarEstadoDeAutor(question.getEstado());
        question.setAutorId(actor.getId());
        repository.guardar(question);
        support.firePropertyChange(STATUS_PROPERTY, null, question.getEstado());
    }

    public void eliminar(int id) { 
        repository.eliminar(id); 
    }

    public void actualizar(Question question, Usuario actor) {
        validarActor(actor);
        if (actor.getRol() != Rol.AUTOR_PREGUNTAS) {
            throw new IllegalArgumentException("Solo un autor puede editar preguntas.");
        }
        questionPolicy.validar(question);
        Question persisted = repository.buscarPorId(question.getId())
                .orElseThrow(() -> new IllegalArgumentException("La pregunta ya no existe."));
        validarPropiedad(persisted, actor);
        if (!persisted.getStateObject().permiteEdicion()) {
            throw new IllegalStateException("La pregunta en estado '" + persisted.getStateObject().getNombre()
                    + "' no permite modificaciones por parte del autor.");
        }
        if (question.getEstado() != persisted.getEstado()) {
            throw new IllegalArgumentException("El estado solo puede cambiarse mediante la transición correspondiente.");
        }
        question.setAutorId(persisted.getAutorId());
        repository.actualizar(question);
        if (persisted.getEstado() != question.getEstado()) {
            support.firePropertyChange(STATUS_PROPERTY, persisted.getEstado(), question.getEstado());
        }
    }

    public void cambiarEstado(Question question, QuestionStatus nuevoEstado, Usuario actor) {
        if (question == null || nuevoEstado == null) {
            throw new IllegalArgumentException("La pregunta y el estado son obligatorios.");
        }
        validarActor(actor);
        if (actor.getRol() != Rol.AUTOR_PREGUNTAS) {
            throw new IllegalArgumentException("Solo el autor puede enviar su pregunta a revisión.");
        }
        Question persisted = repository.buscarPorId(question.getId())
                .orElseThrow(() -> new IllegalArgumentException("La pregunta ya no existe."));
        validarPropiedad(persisted, actor);
        QuestionStatus anterior = persisted.getEstado();
        if (nuevoEstado == QuestionStatus.BORRADOR && anterior == QuestionStatus.RECHAZADA) {
            persisted.getStateObject().restaurarABorrador(persisted);
            repository.actualizar(persisted);
            if (question != persisted) {
                question.setEstado(QuestionStatus.BORRADOR);
            }
            support.firePropertyChange(STATUS_PROPERTY, anterior, QuestionStatus.BORRADOR);
            return;
        }
        if (nuevoEstado != QuestionStatus.PENDIENTE_REVISION) {
            throw new IllegalArgumentException(
                    "El autor solo puede devolver una pregunta rechazada a Borrador o enviarla a Pendiente de revisión."
            );
        }
        persisted.getStateObject().enviarARevision(persisted);
        repository.actualizar(persisted);
        if (question != persisted) {
            question.getStateObject().enviarARevision(question);
        }
        support.firePropertyChange(STATUS_PROPERTY, anterior, nuevoEstado);
    }

    public void asignarRevisorYNotificar(Question question, String email, Usuario actor) {
        List<String> reviewerEmails = email == null
                ? List.of()
                : java.util.Arrays.stream(email.split("[,;]"))
                        .map(String::trim)
                        .filter(value -> !value.isBlank())
                        .toList();
        asignarRevisoresYNotificar(question, reviewerEmails, actor);
    }

    public void asignarRevisoresYNotificar(Question question, List<String> emails, Usuario actor) {
        validarActor(actor);
        if (actor.getRol() != Rol.ADMINISTRADOR) {
            throw new IllegalArgumentException("Solo un administrador puede asignar revisores.");
        }
        if (question == null) {
            throw new IllegalArgumentException("La pregunta es obligatoria.");
        }
        Question persisted = repository.buscarPorId(question.getId())
                .orElseThrow(() -> new IllegalArgumentException("La pregunta ya no existe."));
        if (persisted.getEstado() != QuestionStatus.PENDIENTE_REVISION) {
            throw new IllegalArgumentException("La pregunta debe estar pendiente de revisión.");
        }
        List<String> reviewerEmails = emails == null ? List.of() : emails.stream()
                .filter(java.util.Objects::nonNull)
                .map(String::trim)
                .filter(value -> !value.isBlank())
                .distinct()
                .toList();
        if (reviewerEmails.isEmpty() || reviewerEmails.size() > 3
                || reviewerEmails.stream().anyMatch(value -> !value.contains("@"))) {
            throw new IllegalArgumentException("Seleccione entre 1 y 3 revisores con correos válidos y distintos.");
        }
        persisted.getStateObject().asignarRevisores(persisted, String.join(", ", reviewerEmails));
        if (reviewGateway != null) {
            QuestionStatus newStatus = reviewGateway.assignReviewers(
                    persisted.getId(), reviewerEmails
            );
            if (newStatus != persisted.getEstado()) {
                throw new IllegalStateException("El servicio de revisión devolvió una transición de estado inesperada.");
            }
            if (question != persisted) {
                question.getStateObject().asignarRevisores(question, String.join(", ", reviewerEmails));
            }
            support.firePropertyChange(STATUS_PROPERTY, QuestionStatus.PENDIENTE_REVISION, newStatus);
            return;
        }
        repository.actualizar(persisted);
        if (question != persisted) {
            question.getStateObject().asignarRevisores(question, String.join(", ", reviewerEmails));
        }
        reviewerEmails.forEach(reviewerEmail -> {
            System.out.println("Enviando email a: " + reviewerEmail);
            System.out.println("Asunto: Nueva pregunta asignada para revisión");
            System.out.println("Cuerpo: Tiene una nueva pregunta en estado 'Pendiente de revisión' con ID "
                    + question.getId());
        });
    }

    private void validarActor(Usuario actor) {
        if (actor == null || actor.getId() <= 0 || actor.getRol() == null) {
            throw new IllegalArgumentException("Se requiere un usuario autenticado.");
        }
    }

    private void validarAutorId(int autorId) {
        if (autorId <= 0) {
            throw new IllegalArgumentException("El usuario autor no es válido.");
        }
    }

    private void validarPropiedad(Question question, Usuario actor) {
        if (question.getAutorId() == null || question.getAutorId() != actor.getId()) {
            throw new IllegalArgumentException("Solo puedes editar tus propias preguntas.");
        }
    }

    private void validarEstadoDeAutor(QuestionStatus estado) {
        if (estado != QuestionStatus.BORRADOR) {
            throw new IllegalArgumentException(
                    "Las preguntas nuevas se guardan como borrador y se envían a revisión con su transición."
            );
        }
    }
}