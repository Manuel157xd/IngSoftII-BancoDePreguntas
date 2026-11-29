package com.taller2.microservices.review.repository;

import org.springframework.stereotype.Repository;

import java.sql.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Persistencia independiente para el Microservicio de Revisión por Pares (Database-per-service: reviews.db).
 */
@Repository
public class ReviewMicroserviceRepository {

    private final String dbUrl;

    public ReviewMicroserviceRepository() {
        this("jdbc:sqlite:reviews.db");
    }

    public ReviewMicroserviceRepository(String dbUrl) {
        this.dbUrl = dbUrl;
        initTable();
    }

    private void initTable() {
        String sql = """
            CREATE TABLE IF NOT EXISTS asignaciones_revision (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                pregunta_id INTEGER NOT NULL,
                revisor_email TEXT NOT NULL,
                fecha_asignacion TEXT NOT NULL,
                estado TEXT NOT NULL,
                calificacion INTEGER,
                observaciones TEXT,
                fecha_evaluacion TEXT
            );
        """;
        String historySql = """
            CREATE TABLE IF NOT EXISTS historial_revision (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                legacy_assignment_id INTEGER,
                pregunta_id INTEGER NOT NULL,
                revisor_email TEXT NOT NULL,
                decision TEXT NOT NULL,
                observaciones TEXT NOT NULL,
                fecha_evaluacion TEXT NOT NULL
            );
        """;
        try (Connection conn = DriverManager.getConnection(dbUrl);
             Statement stmt = conn.createStatement()) {
            stmt.execute(sql);
            stmt.execute(historySql);
            ensureLegacyAssignmentColumn(conn);
            stmt.execute("""
                CREATE UNIQUE INDEX IF NOT EXISTS idx_historial_legacy_assignment
                ON historial_revision (legacy_assignment_id)
                """);
            stmt.execute("""
                INSERT OR IGNORE INTO historial_revision
                    (legacy_assignment_id, pregunta_id, revisor_email, decision, observaciones, fecha_evaluacion)
                SELECT id, pregunta_id, revisor_email, estado, observaciones, fecha_evaluacion
                FROM asignaciones_revision
                WHERE fecha_evaluacion IS NOT NULL
                    AND observaciones IS NOT NULL
                    AND TRIM(observaciones) <> ''
                    AND estado IN ('APROBADA', 'RECHAZADA')
                """);
        } catch (SQLException e) {
            throw new IllegalStateException(
                    "No se pudo inicializar o migrar el almacenamiento de revisiones.", e
            );
        }
    }

    private void ensureLegacyAssignmentColumn(Connection conn) throws SQLException {
        boolean columnExists = false;
        try (Statement statement = conn.createStatement();
             ResultSet columns = statement.executeQuery("PRAGMA table_info(historial_revision)")) {
            while (columns.next()) {
                if ("legacy_assignment_id".equals(columns.getString("name"))) {
                    columnExists = true;
                    break;
                }
            }
        }
        if (!columnExists) {
            try (Statement statement = conn.createStatement()) {
                statement.execute("ALTER TABLE historial_revision ADD COLUMN legacy_assignment_id INTEGER");
            }
        }
    }

    public record ReviewAssignment(
            int id,
            int preguntaId,
            String revisorEmail,
            String fechaAsignacion,
            String estado,
            Integer calificacion,
            String observaciones,
            String fechaEvaluacion
    ) {}

    public record ReviewHistory(
            int id,
            int preguntaId,
            String revisorEmail,
            String decision,
            String observaciones,
            String fechaEvaluacion
    ) {}

    public void createAssignment(int preguntaId, String revisorEmail) {
        String checkSql = "SELECT COUNT(*) FROM asignaciones_revision WHERE pregunta_id = ? AND LOWER(revisor_email) = LOWER(?)";
        String insertSql = """
            INSERT INTO asignaciones_revision (pregunta_id, revisor_email, fecha_asignacion, estado)
            VALUES (?, ?, ?, 'PENDIENTE')
        """;
        try (Connection conn = DriverManager.getConnection(dbUrl)) {
            try (PreparedStatement checkPs = conn.prepareStatement(checkSql)) {
                checkPs.setInt(1, preguntaId);
                checkPs.setString(2, revisorEmail.trim());
                try (ResultSet rs = checkPs.executeQuery()) {
                    if (rs.next() && rs.getInt(1) > 0) {
                        return; // Ya se encuentra asignado previamente
                    }
                }
            }
            try (PreparedStatement ps = conn.prepareStatement(insertSql)) {
                ps.setInt(1, preguntaId);
                ps.setString(2, revisorEmail.trim());
                ps.setString(3, LocalDateTime.now().toString());
                ps.executeUpdate();
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error asignando revisor: " + e.getMessage(), e);
        }
    }

    public List<ReviewAssignment> findByRevisor(String revisorEmail) {
        List<ReviewAssignment> list = new ArrayList<>();
        String sql = "SELECT * FROM asignaciones_revision WHERE LOWER(revisor_email) = LOWER(?) ORDER BY id DESC";
        try (Connection conn = DriverManager.getConnection(dbUrl);
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, revisorEmail);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new ReviewAssignment(
                            rs.getInt("id"),
                            rs.getInt("pregunta_id"),
                            rs.getString("revisor_email"),
                            rs.getString("fecha_asignacion"),
                            rs.getString("estado"),
                            rs.getObject("calificacion") != null ? rs.getInt("calificacion") : null,
                            rs.getString("observaciones"),
                            rs.getString("fecha_evaluacion")
                    ));
                }
            }
        } catch (SQLException e) {
            System.err.println("[ReviewMicroserviceRepository] Error en findByRevisor: " + e.getMessage());
        }
        return list;
    }

    public List<ReviewAssignment> findByPreguntaId(int preguntaId) {
        List<ReviewAssignment> list = new ArrayList<>();
        String sql = "SELECT * FROM asignaciones_revision WHERE pregunta_id = ?";
        try (Connection conn = DriverManager.getConnection(dbUrl);
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, preguntaId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new ReviewAssignment(
                            rs.getInt("id"),
                            rs.getInt("pregunta_id"),
                            rs.getString("revisor_email"),
                            rs.getString("fecha_asignacion"),
                            rs.getString("estado"),
                            rs.getObject("calificacion") != null ? rs.getInt("calificacion") : null,
                            rs.getString("observaciones"),
                            rs.getString("fecha_evaluacion")
                    ));
                }
            }
        } catch (SQLException e) {
            System.err.println("[ReviewMicroserviceRepository] Error en findByPreguntaId: " + e.getMessage());
        }
        return list;
    }

    public List<ReviewHistory> findHistoryByPreguntaId(int preguntaId) {
        List<ReviewHistory> history = new ArrayList<>();
        String sql = """
            SELECT id, pregunta_id, revisor_email, decision, observaciones, fecha_evaluacion
            FROM historial_revision
            WHERE pregunta_id = ?
            ORDER BY fecha_evaluacion ASC, id ASC
        """;
        try (Connection conn = DriverManager.getConnection(dbUrl);
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, preguntaId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    history.add(new ReviewHistory(
                            rs.getInt("id"),
                            rs.getInt("pregunta_id"),
                            rs.getString("revisor_email"),
                            rs.getString("decision"),
                            rs.getString("observaciones"),
                            rs.getString("fecha_evaluacion")
                    ));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error consultando el historial de revisiones: " + e.getMessage(), e);
        }
        return history;
    }

    public void recordEvaluation(int preguntaId, String revisorEmail, String resultado, String observaciones) {
        String updateSql = """
            UPDATE asignaciones_revision SET
                estado = ?,
                observaciones = ?,
                fecha_evaluacion = ?
            WHERE pregunta_id = ? AND LOWER(revisor_email) = LOWER(?)
        """;
        String historySql = """
            INSERT INTO historial_revision
                (pregunta_id, revisor_email, decision, observaciones, fecha_evaluacion)
            VALUES (?, ?, ?, ?, ?)
        """;
        String evaluatedAt = LocalDateTime.now().toString();
        try (Connection conn = DriverManager.getConnection(dbUrl)) {
            conn.setAutoCommit(false);
            try (PreparedStatement update = conn.prepareStatement(updateSql);
                 PreparedStatement insert = conn.prepareStatement(historySql)) {
                update.setString(1, resultado);
                update.setString(2, observaciones);
                update.setString(3, evaluatedAt);
                update.setInt(4, preguntaId);
                update.setString(5, revisorEmail);
                if (update.executeUpdate() != 1) {
                    throw new IllegalArgumentException("No existe una asignación de revisión para ese revisor.");
                }

                insert.setInt(1, preguntaId);
                insert.setString(2, revisorEmail.trim());
                insert.setString(3, resultado);
                insert.setString(4, observaciones);
                insert.setString(5, evaluatedAt);
                insert.executeUpdate();
                conn.commit();
            } catch (SQLException | RuntimeException exception) {
                conn.rollback();
                throw exception;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error registrando evaluación: " + e.getMessage(), e);
        }
    }
}
