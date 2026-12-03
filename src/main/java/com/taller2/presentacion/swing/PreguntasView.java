package com.taller2.presentacion.swing;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import com.taller2.negocio.model.Question;
import com.taller2.negocio.model.QuestionStatus;
import com.taller2.negocio.model.Usuario;
import com.taller2.negocio.model.Rol;
import com.taller2.presentacion.controller.QuestionController;
import com.taller2.presentacion.controller.ReviewController;
import com.taller2.negocio.service.ReviewGateway;
import com.taller2.negocio.service.UsuarioService;

public class PreguntasView extends JFrame {
    private final QuestionController controller;
    private final ReviewController reviewController;
    private final UsuarioService usuarioService;
    private final Usuario usuario;
    private final JComboBox<Question> questions = new JComboBox<>();
    private final JTextField id = new JTextField();
    private final JTextField name = new JTextField();
    
    // Campos Diseño Centrado en Evidencia (DCE)
    private final JTextArea context = new JTextArea(3, 30);
    private final JTextArea text = new JTextArea(3, 30);
    private final JTextField options = new JTextField();
    private final JComboBox<Integer> correctOption = new JComboBox<>();
    private final JTextArea justification = new JTextArea(2, 30);
    private final JTextField bibliography = new JTextField();
    private final JTextField competency = new JTextField();
    private final JTextField topic = new JTextField();
    private final JTextField subtopic = new JTextField();
    private final JComboBox<String> difficulty = new JComboBox<>(new String[]{"Bajo", "Medio", "Alto"});
    
    private final JComboBox<QuestionStatus> status = new JComboBox<>(QuestionStatus.values());
    private final JButton save = new JButton("Guardar / Validar");
    private final JButton sendToReview = new JButton("Enviar a Revisión (HU2)");
    private final JButton assignReviewers = new JButton("Asignar revisores");
    private final JTabbedPane tabs = new JTabbedPane();
    private QuestionSearchView searchView;
    
    // Paginación y Filtros
    private int currentPage = 0;
    private final int pageSize = 10;
    private final JLabel pageLabel = new JLabel("Pág 1");
    private final StatisticsView statisticsView;
    private final PieChartView pieChartView;

    public PreguntasView(QuestionController controller, Usuario usuario) {
        this(controller, usuario, null, null);
    }

    public PreguntasView(QuestionController controller, Usuario usuario, ReviewController reviewController) {
        this(controller, usuario, reviewController, null);
    }

    public PreguntasView(
            QuestionController controller,
            Usuario usuario,
            ReviewController reviewController,
            UsuarioService usuarioService
    ) {
        this.controller = controller;
        this.usuario = usuario;
        this.reviewController = reviewController;
        this.usuarioService = usuarioService;
        statisticsView = new StatisticsView(controller, usuario);
        pieChartView = new PieChartView(controller, usuario);
        initComponents();
        configurarRenderizadorEstados();
        if (usuario.getRol() == Rol.REVISOR) {
            cargarBusqueda();
        } else {
            cargarPreguntas();
        }
    }

    private void initComponents() {
        setTitle(usuario.getRol() == Rol.AUTOR_PREGUNTAS
            ? "Mis preguntas Saber Pro - DCE"
            : "Banco de preguntas Saber Pro - DCE");
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        questions.addActionListener(e -> cargarPreguntaSeleccionada());
        vincularOpcionesCorrectas(options, correctOption);
        id.setEditable(false);
        status.setEnabled(false);
        searchView = new QuestionSearchView(List.of(), this::seleccionarPreguntaDesdeBusqueda);
        tabs.addChangeListener(event -> {
            if (tabs.getSelectedComponent() == searchView) {
                cargarBusqueda();
            }
        });

        // Panel superior: acceso a la búsqueda y selección de pregunta
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JButton searchQuestions = new JButton("Buscar preguntas...");
        searchQuestions.addActionListener(e -> buscarPreguntas());
        if (usuario.getRol() != Rol.REVISOR) {
            top.add(searchQuestions);
            top.add(new JLabel("Pregunta seleccionada:"));
            top.add(questions);
            if (usuario.getRol() == Rol.AUTOR_PREGUNTAS) {
                JButton nueva = new JButton("Nueva");
                nueva.addActionListener(e -> limpiarFormulario());
                top.add(nueva);
            }
        }

        // Formulario central
        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        int row = 0;
        agregarCampo(form, "Id:", id, row++);
        agregarCampo(form, "Nombre:", name, row++);
        agregarCampo(form, "Competencia:", competency, row++);
        agregarCampo(form, "Tema:", topic, row++);
        agregarCampo(form, "Subtema:", subtopic, row++);
        agregarCampo(form, "Nivel Dificultad:", difficulty, row++);
        agregarCampo(form, "Contexto:", new JScrollPane(context), row++);
        agregarCampo(form, "Pregunta Directa:", new JScrollPane(text), row++);
        agregarCampo(form, "4 Distractores (separados por |):", options, row++);
        agregarCampo(form, "Respuesta correcta (0-3):", correctOption, row++);
        agregarCampo(form, "Justificación:", new JScrollPane(justification), row++);
        agregarCampo(form, "Bibliografía:", bibliography, row++);
        agregarCampo(form, "Estado:", status, row++);

        // Botones de acción
        save.addActionListener(e -> guardar());
        sendToReview.addActionListener(e -> enviarARevision());

        assignReviewers.addActionListener(e -> asignarRevisor());

        JPanel buttons = new JPanel();
        if (controller.puedeAsignarRevisor(usuario)) {
            assignReviewers.setEnabled(false);
            buttons.add(assignReviewers);
        }
        if (usuario.getRol() == Rol.AUTOR_PREGUNTAS && reviewController != null) {
            JButton reviewHistory = new JButton("Historial de revisiones");
            reviewHistory.addActionListener(e -> mostrarHistorialRevisiones());
            buttons.add(reviewHistory);
        }
        if (usuario.getRol() == Rol.AUTOR_PREGUNTAS) {
            buttons.add(save);
            buttons.add(sendToReview);
        }

        GridBagConstraints bc = new GridBagConstraints();
        bc.gridx = 1; bc.gridy = row; bc.insets = new Insets(5, 5, 5, 5);
        form.add(buttons, bc);

        // Panel inferior: Estadísticas y Paginación
        JPanel bottomPanel = new JPanel(new BorderLayout());
        JPanel paginationPanel = new JPanel(new FlowLayout(FlowLayout.CENTER));
        JButton prev = new JButton("< Anterior");
        prev.addActionListener(e -> { 
            if (currentPage > 0) { 
                currentPage--; 
                cargarPreguntas(); 
            } 
        });
        JButton next = new JButton("Siguiente >");
        next.addActionListener(e -> { 
            int totalResultados = controller.contarPorFiltro(usuario, "");
            int totalPaginas = (int) Math.ceil((double) totalResultados / pageSize);
            if (currentPage + 1 < totalPaginas) {
                currentPage++; 
                cargarPreguntas(); 
            }
        });
        paginationPanel.add(prev);
        paginationPanel.add(pageLabel);
        paginationPanel.add(next);
        
        JPanel observers = new JPanel(new GridLayout(1, 2));
        observers.add(statisticsView);
        observers.add(pieChartView);
        
        bottomPanel.add(observers, BorderLayout.CENTER);
        bottomPanel.add(paginationPanel, BorderLayout.SOUTH);

        JScrollPane scrollForm = new JScrollPane(form);
        JSplitPane center = new JSplitPane(JSplitPane.VERTICAL_SPLIT, scrollForm, bottomPanel);
        center.setResizeWeight(0.75);
        
        JPanel questionsTab = new JPanel(new BorderLayout());
        questionsTab.add(top, BorderLayout.NORTH);
        questionsTab.add(center, BorderLayout.CENTER);
        if (usuario.getRol() != Rol.REVISOR) {
            tabs.addTab("Preguntas", questionsTab);
        }
        tabs.addTab("Búsqueda", searchView);
        add(tabs, BorderLayout.CENTER);
        setSize(1000, 800);
        setLocationRelativeTo(null);
    }

    private void configurarRenderizadorEstados() {
        status.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus) {
                Component c = super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                if (value == QuestionStatus.BORRADOR) setForeground(Color.GRAY);
                else if (value == QuestionStatus.PENDIENTE_REVISION) setForeground(new Color(204, 102, 0));
                else if (value == QuestionStatus.RECHAZADA) setForeground(Color.RED);
                else if (value == QuestionStatus.APROBADA) setForeground(Color.GREEN);
                else if (value == QuestionStatus.EN_REVISION) setForeground(Color.BLUE);
                else if (value == QuestionStatus.PUBLICADA) setForeground(new Color(0, 128, 128));
                else if (value == QuestionStatus.ARCHIVADA) setForeground(new Color(128, 0, 128));
                else setForeground(Color.BLACK);
                
                if (isSelected) setForeground(Color.WHITE);
                return c;
            }
        });
    }

    private void agregarCampo(JPanel panel, String label, Component component, int row) {
        GridBagConstraints left = new GridBagConstraints();
        left.gridx = 0; left.gridy = row; left.anchor = GridBagConstraints.NORTHWEST;
        left.insets = new Insets(5, 5, 5, 5);
        panel.add(new JLabel(label), left);
        GridBagConstraints right = new GridBagConstraints();
        right.gridx = 1; right.gridy = row; right.weightx = 1; right.fill = GridBagConstraints.HORIZONTAL;
        right.insets = new Insets(5, 5, 5, 5);
        panel.add(component, right);
    }

    static void seleccionarPrimeraOpcionSiExiste(JComboBox<?> combo) {
        if (combo != null && combo.getItemCount() > 0) {
            combo.setSelectedIndex(0);
        }
    }

    static void vincularOpcionesCorrectas(JTextField options, JComboBox<Integer> correctOption) {
        DocumentListener listener = new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent event) {
                actualizarDesdeTexto();
            }

            @Override
            public void removeUpdate(DocumentEvent event) {
                actualizarDesdeTexto();
            }

            @Override
            public void changedUpdate(DocumentEvent event) {
                actualizarDesdeTexto();
            }

            private void actualizarDesdeTexto() {
                long count = Arrays.stream(options.getText().split("\\|", -1))
                        .filter(option -> !option.isBlank())
                        .count();
                actualizarOpcionesCorrectas(correctOption, (int) count,
                        correctOption.getSelectedIndex());
            }
        };
        options.getDocument().addDocumentListener(listener);
        listener.insertUpdate(null);
    }

    private void cargarPreguntas() {
        List<Question> paginadas = controller.listarPaginado(usuario, "", currentPage, pageSize);
        int totalResultados = controller.contarPorFiltro(usuario, "");
        int totalPaginas = (int) Math.ceil((double) totalResultados / pageSize);
        if (totalPaginas == 0) totalPaginas = 1;

        questions.setModel(new DefaultComboBoxModel<>(paginadas.toArray(new Question[0])));
        pageLabel.setText("Pág " + (currentPage + 1) + " de " + totalPaginas);
        
        if (questions.getItemCount() > 0) {
            questions.setSelectedIndex(0);
        } else {
            limpiarFormulario();
        }
    }

    private void cargarPreguntaSeleccionada() {
        Question question = (Question) questions.getSelectedItem();
        if (question == null) {
            assignReviewers.setEnabled(false);
            return;
        }

        id.setText(String.valueOf(question.getId()));
        name.setText(question.getNombre() != null ? question.getNombre() : "");
        text.setText(question.getTexto() != null ? question.getTexto() : "");
        
        List<String> opciones = question.getOpciones();
        if (opciones != null) {
            options.setText(String.join("|", opciones));
            actualizarOpcionesCorrectas(opciones.size(), question.getRespuestaCorrecta());
        } else {
            options.setText("");
            actualizarOpcionesCorrectas(0, 0);
        }

        status.setSelectedItem(question.getEstado());
        sendToReview.setText(question.getEstado() == QuestionStatus.RECHAZADA
                ? "Volver a Borrador"
                : "Enviar a Revisión (HU2)");

        context.setText(question.getContexto() != null ? question.getContexto() : "");
        competency.setText(question.getCompetencia() != null ? question.getCompetencia() : "");
        topic.setText(question.getTema() != null ? question.getTema() : "");
        subtopic.setText(question.getSubtema() != null ? question.getSubtema() : "");
        difficulty.setSelectedItem(question.getNivelDificultad());
        justification.setText(question.getJustificacion() != null ? question.getJustificacion() : "");
        bibliography.setText(question.getBibliografia() != null ? question.getBibliografia() : "");
        boolean editable = usuario.getRol() != Rol.AUTOR_PREGUNTAS || question.getStateObject().permiteEdicion();
        save.setEnabled(editable);
        save.setToolTipText(editable ? null : "La pregunta en estado '" + question.getStateObject().getNombre() + "' no permite modificaciones.");
        assignReviewers.setEnabled(controller.puedeAsignarRevisor(usuario)
                && question.getEstado() == QuestionStatus.PENDIENTE_REVISION);
    }

    private void limpiarFormulario() {
        questions.setSelectedItem(null);
        id.setText(""); name.setText(""); text.setText(""); options.setText("");
        context.setText(""); justification.setText(""); bibliography.setText("");
        competency.setText(""); topic.setText(""); subtopic.setText("");
        seleccionarPrimeraOpcionSiExiste(difficulty);
        actualizarOpcionesCorrectas(0, 0);
        if (status.getItemCount() > 0) {
            status.setSelectedItem(QuestionStatus.BORRADOR);
        }
        sendToReview.setText("Enviar a Revisión (HU2)");
        save.setEnabled(true);
        save.setToolTipText(null);
        assignReviewers.setEnabled(false);
    }

    private void actualizarOpcionesCorrectas(int size, int selected) {
        actualizarOpcionesCorrectas(correctOption, size, selected);
    }

    private static void actualizarOpcionesCorrectas(JComboBox<Integer> correctOption,
            int size, int selected) {
        int previousSelection = selected;
        correctOption.removeAllItems();
        for (int i = 0; i < size; i++) {
            correctOption.addItem(i);
        }
        if (size > 0) {
            correctOption.setSelectedIndex(Math.min(Math.max(previousSelection, 0), size - 1));
        }
    }

    private List<String> leerOpciones() {
        return new ArrayList<>(Arrays.asList(options.getText().split("\\|", -1)));
    }

    private void guardar() {
        try {
            List<String> questionOptions = leerOpciones();
            Question selectedQuestion = preguntaSeleccionada();

            int selectedOption = correctOption.getSelectedItem() instanceof Integer
                    ? (Integer) correctOption.getSelectedItem() : 0;
            actualizarOpcionesCorrectas(questionOptions.size(), selectedOption);
            
            Question nueva = new Question(
                    name.getText().trim(),
                    text.getText().trim(),
                    questionOptions,
                    selectedOption,
                    (QuestionStatus) status.getSelectedItem(),
                    context.getText().trim(),
                    justification.getText().trim(),
                    bibliography.getText().trim(),
                    competency.getText().trim(),
                    topic.getText().trim(),
                    subtopic.getText().trim(),
                    (String) difficulty.getSelectedItem(),
                    selectedQuestion == null ? null : selectedQuestion.getRevisorAsignado()
            );

            if (!id.getText().isBlank()) {
                nueva.setId(Integer.parseInt(id.getText()));
                controller.actualizar(usuario, nueva);
            } else {
                controller.guardar(usuario, nueva);
            }
            
            cargarPreguntas();
            JOptionPane.showMessageDialog(this, "Pregunta guardada correctamente.");
        } catch (RuntimeException exception) {
            JOptionPane.showMessageDialog(this, exception.getMessage(), "Error de Validación",
                    JOptionPane.WARNING_MESSAGE);
        }
    }

    private void enviarARevision() {
        Question question = (Question) questions.getSelectedItem();
        if (question == null) {
            JOptionPane.showMessageDialog(this, "Selecciona una pregunta para enviar a revisión.",
                    "Aviso", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        if (question.getEstado() == QuestionStatus.RECHAZADA) {
            try {
                controller.cambiarEstado(usuario, question, QuestionStatus.BORRADOR);
                cargarPreguntas();
                JOptionPane.showMessageDialog(this,
                        "La pregunta volvió a Borrador. Ya puedes editarla y enviarla nuevamente a revisión.",
                        "Pregunta restaurada", JOptionPane.INFORMATION_MESSAGE);
            } catch (RuntimeException exception) {
                JOptionPane.showMessageDialog(this, exception.getMessage(), "No se pudo restaurar la pregunta",
                        JOptionPane.WARNING_MESSAGE);
            }
            return;
        }
        if (question.getEstado() != QuestionStatus.BORRADOR) {
            JOptionPane.showMessageDialog(this,
                    "Solo se pueden enviar a revisión preguntas en estado 'Borrador'.\nEstado actual: " + question.getEstado(),
                    "Transición no permitida", JOptionPane.WARNING_MESSAGE);
            return;
        }
        try {
            controller.cambiarEstado(usuario, question, QuestionStatus.PENDIENTE_REVISION);
            cargarPreguntas();
            JOptionPane.showMessageDialog(this,
                    "¡Pregunta enviada a revisión exitosamente! (HU2)\nEstado: Pendiente de revisión.\nAhora el administrador podrá asignarle revisores.",
                    "Transición de Estado Exitosa", JOptionPane.INFORMATION_MESSAGE);
        } catch (RuntimeException exception) {
            JOptionPane.showMessageDialog(this, exception.getMessage(), "Error al enviar a revisión",
                    JOptionPane.WARNING_MESSAGE);
        }
    }

    private void asignarRevisor() {
        Question question = (Question) questions.getSelectedItem();
        if (question == null) return;
        if (usuarioService == null) {
            JOptionPane.showMessageDialog(this, "No se configuró el directorio de revisores.",
                    "No se puede asignar", JOptionPane.WARNING_MESSAGE);
            return;
        }
        try {
            List<Usuario> reviewers = usuarioService.listarRevisores();
            if (reviewers.isEmpty()) {
                JOptionPane.showMessageDialog(this,
                        "No hay revisores activos disponibles en el servicio de Identidad.",
                        "Sin revisores", JOptionPane.INFORMATION_MESSAGE);
                return;
            }
            List<JCheckBox> checkboxes = new ArrayList<>();
            JPanel reviewerList = new JPanel(new GridLayout(0, 1, 4, 4));
            JLabel selectionCount = new JLabel("Seleccionados: 0 de 3");
            for (Usuario reviewer : reviewers) {
                JCheckBox checkbox = new JCheckBox(
                        reviewer.getNombreCompleto() + " <" + reviewer.getLogin() + ">"
                );
                checkbox.putClientProperty("reviewer", reviewer);
                checkboxes.add(checkbox);
                reviewerList.add(checkbox);
                checkbox.addItemListener(event -> {
                    actualizarDisponibilidadRevisores(checkboxes);
                    long selectedCount = checkboxes.stream().filter(JCheckBox::isSelected).count();
                    selectionCount.setText("Seleccionados: " + selectedCount + " de 3");
                });
            }
            JPanel selectionPanel = new JPanel(new BorderLayout(4, 4));
            selectionPanel.add(selectionCount, BorderLayout.NORTH);
            selectionPanel.add(new JScrollPane(reviewerList), BorderLayout.CENTER);

            int result = JOptionPane.showConfirmDialog(
                    this, selectionPanel, "Seleccionar hasta 3 revisores",
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE
            );
            if (result != JOptionPane.OK_OPTION) {
                return;
            }
            List<String> emails = checkboxes.stream()
                    .filter(JCheckBox::isSelected)
                    .map(checkbox -> (Usuario) checkbox.getClientProperty("reviewer"))
                    .map(Usuario::getLogin)
                    .toList();
            if (emails.isEmpty()) {
                JOptionPane.showMessageDialog(this, "Selecciona al menos un revisor.",
                        "Selección requerida", JOptionPane.WARNING_MESSAGE);
                return;
            }
            controller.asignarRevisores(usuario, question, emails);
            cargarPreguntas();
            JOptionPane.showMessageDialog(this,
                    "Revisores asignados: " + String.join(", ", emails)
                            + "\nLas notificaciones se enviaron al servicio de Notificaciones.");
        } catch (RuntimeException exception) {
            JOptionPane.showMessageDialog(this, exception.getMessage(), "No se pudo asignar el revisor",
                    JOptionPane.WARNING_MESSAGE);
        }
    }

    private void buscarPreguntas() {
        tabs.setSelectedComponent(searchView);
    }

    private void cargarBusqueda() {
        try {
            searchView.setQuestions(controller.listarTodas(usuario));
        } catch (RuntimeException exception) {
            JOptionPane.showMessageDialog(this, exception.getMessage(),
                    "No se pudo cargar la búsqueda", JOptionPane.WARNING_MESSAGE);
        }
    }

    private void seleccionarPreguntaDesdeBusqueda(Question question) {
        if (usuario.getRol() == Rol.REVISOR) {
            String details = """
                    Estado: %s
                    Contexto: %s
                    Pregunta: %s
                    Opciones: %s
                    """.formatted(
                    question.getEstado(),
                    question.getContexto(),
                    question.getTexto(),
                    String.join(" | ", question.getOpciones())
            );
            JOptionPane.showMessageDialog(
                    this, details, question.getNombre(), JOptionPane.INFORMATION_MESSAGE
            );
            return;
        }
        boolean alreadyListed = false;
        for (int index = 0; index < questions.getItemCount(); index++) {
            if (questions.getItemAt(index).getId() == question.getId()) {
                alreadyListed = true;
                break;
            }
        }
        if (!alreadyListed) {
            questions.addItem(question);
        }
        questions.setSelectedItem(question);
        tabs.setSelectedIndex(0);
    }

    private Question preguntaSeleccionada() {
        Object selected = questions.getSelectedItem();
        return selected instanceof Question question ? question : null;
    }

    static void actualizarDisponibilidadRevisores(List<JCheckBox> checkboxes) {
        long selected = checkboxes.stream().filter(JCheckBox::isSelected).count();
        checkboxes.stream()
                .filter(checkbox -> !checkbox.isSelected())
                .forEach(checkbox -> checkbox.setEnabled(selected < 3));
    }

    private void mostrarHistorialRevisiones() {
        Question question = (Question) questions.getSelectedItem();
        if (question == null) {
            JOptionPane.showMessageDialog(this, "Selecciona una pregunta para consultar su historial.");
            return;
        }
        try {
            List<ReviewGateway.ReviewHistory> history =
                    reviewController.listQuestionHistory(question.getId());
            if (history.isEmpty()) {
                JOptionPane.showMessageDialog(this, "Esta pregunta aún no tiene revisiones.");
                return;
            }
            String details = history.stream()
                    .map(item -> """
                            Revisor: %s
                            Decisión: %s
                            Fecha: %s
                            Observaciones: %s
                            """.formatted(
                            item.reviewerEmail(), item.decision(), item.evaluatedAt(), item.observation()
                    ))
                    .collect(java.util.stream.Collectors.joining("\n"));
            JOptionPane.showMessageDialog(
                    this, details, "Historial de revisiones - " + question.getNombre(),
                    JOptionPane.INFORMATION_MESSAGE
            );
        } catch (RuntimeException exception) {
            JOptionPane.showMessageDialog(
                    this, exception.getMessage(), "No se pudo consultar el historial",
                    JOptionPane.WARNING_MESSAGE
            );
        }
    }

}