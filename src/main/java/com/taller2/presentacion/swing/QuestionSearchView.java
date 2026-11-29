package com.taller2.presentacion.swing;

import com.taller2.negocio.model.Question;
import com.taller2.negocio.model.QuestionStatus;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.table.AbstractTableModel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

public class QuestionSearchView extends JPanel {
    private static final int PAGE_SIZE = 10;

    private List<Question> questions;
    private final Consumer<Question> onSelect;
    private final JTextField textFilter = new JTextField(16);
    private final JTextField competencyFilter = new JTextField(12);
    private final JTextField topicFilter = new JTextField(12);
    private final JTextField subtopicFilter = new JTextField(12);
    private final JComboBox<String> difficultyFilter =
            new JComboBox<>(new String[]{"Todas", "Bajo", "Medio", "Alto"});
    private final JComboBox<Object> statusFilter = new JComboBox<>();
    private final QuestionTableModel tableModel = new QuestionTableModel();
    private final JTable resultsTable = new JTable(tableModel);
    private final JLabel resultCount = new JLabel();
    private final JLabel pageLabel = new JLabel();
    private final JLabel resultsMessage = new JLabel("Define uno o varios filtros para buscar preguntas.");
    private List<Question> filteredQuestions = List.of();
    private int currentPage;
    private boolean searched;

    public QuestionSearchView(List<Question> questions, Consumer<Question> onSelect) {
        this.questions = List.copyOf(questions);
        this.onSelect = onSelect;
        initComponents();
    }

    private void initComponents() {
        setLayout(new BorderLayout(6, 8));
        statusFilter.addItem("Todos los estados");
        for (QuestionStatus status : QuestionStatus.values()) {
            statusFilter.addItem(status);
        }

        JPanel top = new JPanel(new BorderLayout(4, 8));
        JPanel filters = new JPanel();
        filters.setLayout(new javax.swing.BoxLayout(filters, javax.swing.BoxLayout.Y_AXIS));
        filters.setBorder(BorderFactory.createTitledBorder("Filtros (se pueden combinar)"));
        addFilter(filters, "Texto / nombre:", textFilter);
        addFilter(filters, "Competencia:", competencyFilter);
        addFilter(filters, "Tema:", topicFilter);
        addFilter(filters, "Subtema:", subtopicFilter);
        addFilter(filters, "Dificultad:", difficultyFilter);
        addFilter(filters, "Estado:", statusFilter);
        top.add(filters, BorderLayout.CENTER);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 0));
        JButton searchButton = new JButton("Buscar");
        searchButton.addActionListener(event -> applyFilters());
        actions.add(searchButton);

        JButton clearButton = new JButton("Limpiar filtros");
        clearButton.addActionListener(event -> {
            textFilter.setText("");
            competencyFilter.setText("");
            topicFilter.setText("");
            subtopicFilter.setText("");
            difficultyFilter.setSelectedIndex(0);
            statusFilter.setSelectedIndex(0);
            searched = false;
            filteredQuestions = List.of();
            currentPage = 0;
            showCurrentPage();
        });
        actions.add(clearButton);
        JButton openQuestion = new JButton("Abrir pregunta seleccionada");
        openQuestion.addActionListener(event -> selectQuestion());
        actions.add(openQuestion);
        top.add(actions, BorderLayout.SOUTH);

        resultsTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        resultsTable.setFillsViewportHeight(true);
        resultsTable.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent event) {
                if (event.getClickCount() == 2) {
                    selectQuestion();
                }
            }
        });

        JPanel results = new JPanel(new BorderLayout(4, 4));
        results.add(resultsMessage, BorderLayout.NORTH);
        results.add(new JScrollPane(resultsTable), BorderLayout.CENTER);

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        footer.add(resultCount);
        JButton previous = new JButton("Anterior");
        previous.addActionListener(event -> {
            if (currentPage > 0) {
                currentPage--;
                showCurrentPage();
            }
        });
        JButton next = new JButton("Siguiente");
        next.addActionListener(event -> {
            if ((currentPage + 1) * PAGE_SIZE < filteredQuestions.size()) {
                currentPage++;
                showCurrentPage();
            }
        });
        footer.add(previous);
        footer.add(pageLabel);
        footer.add(next);
        results.add(footer, BorderLayout.SOUTH);

        add(top, BorderLayout.NORTH);
        add(results, BorderLayout.CENTER);
    }

    private static void addFilter(JPanel filters, String label, java.awt.Component input) {
        JPanel row = new JPanel(new BorderLayout(2, 2));
        row.setAlignmentX(LEFT_ALIGNMENT);
        row.add(new JLabel(label), BorderLayout.NORTH);
        row.add(input, BorderLayout.CENTER);
        input.setPreferredSize(new Dimension(200, 25));
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, row.getPreferredSize().height));
        filters.add(row);
    }

    private void applyFilters() {
        searched = true;
        String text = textFilter.getText();
        String competency = competencyFilter.getText();
        String topic = topicFilter.getText();
        String subtopic = subtopicFilter.getText();
        String difficulty = (String) difficultyFilter.getSelectedItem();
        Object selectedStatus = statusFilter.getSelectedItem();
        QuestionStatus status = selectedStatus instanceof QuestionStatus value ? value : null;

        filteredQuestions = filterQuestions(
                questions, text, competency, topic, subtopic, difficulty, status
        );
        currentPage = 0;
        showCurrentPage();
    }

    static List<Question> filterQuestions(
            List<Question> questions,
            String text,
            String competency,
            String topic,
            String subtopic,
            String difficulty,
            QuestionStatus status
    ) {
        return questions.stream()
                .filter(question -> matches(question.getNombre(), text)
                        || matches(question.getTexto(), text)
                        || matches(question.getContexto(), text)
                        || isBlank(text))
                .filter(question -> matches(question.getCompetencia(), competency))
                .filter(question -> matches(question.getTema(), topic))
                .filter(question -> matches(question.getSubtema(), subtopic))
                .filter(question -> isBlank(difficulty) || "Todas".equalsIgnoreCase(difficulty)
                        || equalsIgnoreCase(question.getNivelDificultad(), difficulty))
                .filter(question -> status == null || question.getEstado() == status)
                .toList();
    }

    private static boolean matches(String value, String filter) {
        return isBlank(filter) || value != null
                && value.toLowerCase(Locale.ROOT).contains(filter.trim().toLowerCase(Locale.ROOT));
    }

    private static boolean equalsIgnoreCase(String left, String right) {
        return left != null && left.equalsIgnoreCase(right);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private void showCurrentPage() {
        int start = currentPage * PAGE_SIZE;
        int end = Math.min(start + PAGE_SIZE, filteredQuestions.size());
        tableModel.setQuestions(new ArrayList<>(filteredQuestions.subList(start, end)));
        int totalPages = Math.max(1, (int) Math.ceil((double) filteredQuestions.size() / PAGE_SIZE));
        pageLabel.setText("Página " + (currentPage + 1) + " de " + totalPages);
        resultCount.setText(searched ? filteredQuestions.size() + " resultados" : "");
        resultsMessage.setText(!searched
                ? "Define uno o varios filtros para buscar preguntas."
                : filteredQuestions.isEmpty()
                        ? "No se encontraron preguntas con esos filtros."
                        : filteredQuestions.size() + " preguntas encontradas.");
    }

    void setQuestions(List<Question> questions) {
        this.questions = List.copyOf(questions);
        if (searched) {
            applyFilters();
        }
    }

    private void selectQuestion() {
        int selectedRow = resultsTable.getSelectedRow();
        if (selectedRow < 0) {
            return;
        }
        int modelRow = resultsTable.convertRowIndexToModel(selectedRow);
        onSelect.accept(tableModel.questionAt(modelRow));
    }

    private static final class QuestionTableModel extends AbstractTableModel {
        private static final String[] COLUMNS =
                {"ID", "Nombre", "Competencia", "Tema", "Subtema", "Dificultad", "Estado"};
        private List<Question> questions = List.of();

        void setQuestions(List<Question> questions) {
            this.questions = List.copyOf(questions);
            fireTableDataChanged();
        }

        Question questionAt(int row) {
            return questions.get(row);
        }

        @Override
        public int getRowCount() {
            return questions.size();
        }

        @Override
        public int getColumnCount() {
            return COLUMNS.length;
        }

        @Override
        public String getColumnName(int column) {
            return COLUMNS[column];
        }

        @Override
        public Object getValueAt(int row, int column) {
            Question question = questions.get(row);
            return switch (column) {
                case 0 -> question.getId();
                case 1 -> question.getNombre();
                case 2 -> question.getCompetencia();
                case 3 -> question.getTema();
                case 4 -> question.getSubtema();
                case 5 -> question.getNivelDificultad();
                case 6 -> question.getEstado();
                default -> throw new IndexOutOfBoundsException("Columna no válida: " + column);
            };
        }
    }
}
