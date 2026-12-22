package com.corporativoTI.SistemaInteligenteTI.incidents.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StreamUtils;

/**
 * RF-13 (T-66): la migración V4 añade {@code knowledge_status} a {@code incidents}, convierte los
 * incidentes resueltos ya existentes y hace cumplir sus restricciones en la propia base de datos.
 * Cada prueba es transaccional (PostgreSQL admite DDL transaccional), así que no deja rastro.
 */
@SpringBootTest
@Transactional
class SolutionReviewMigrationTest {

    private static final String MIGRATION_SCRIPT = "db/migration/V4__solution_review.sql";
    private static final String SOLUTION =
            "Se reinició el servicio de sincronización y se recreó el perfil de correo.";

    @Autowired private JdbcTemplate jdbc;
    @Autowired private Flyway flyway;

    private long supervisorId;
    private long technicianId;

    @BeforeEach
    void setUp() {
        supervisorId = userId("laura.supervisora");
        technicianId =
                jdbc.queryForObject(
                        "SELECT id FROM users WHERE role = 'TECHNICIAN' ORDER BY id LIMIT 1", Long.class);
    }

    private long userId(String username) {
        return jdbc.queryForObject("SELECT id FROM users WHERE username = ?", Long.class, username);
    }

    /** Inserta un incidente por SQL directo, sin pasar por la entidad. */
    private void insertRaw(String title, String status, Boolean indexed, String knowledgeStatus) {
        boolean resolved = status.equals("RESOLVED");
        boolean assigned = !status.equals("REGISTERED");
        jdbc.update(
                "INSERT INTO incidents (title, description, status, classification_status, type,"
                        + " priority, area, created_by, assigned_to, solution, closure_reason, indexed,"
                        + " closed_at, knowledge_status)"
                        + " VALUES (?, 'Descripción', ?, 'AI_CLASSIFIED', 'BUG', 'HIGH', 'APPLICATIONS',"
                        + " ?, ?, ?, ?, ?, ?, ?)",
                title,
                status,
                supervisorId,
                assigned ? technicianId : null,
                resolved ? SOLUTION : null,
                status.equals("CLOSED_WITHOUT_SOLUTION") ? "DUPLICATE" : null,
                indexed,
                resolved || status.equals("CLOSED_WITHOUT_SOLUTION")
                        ? new java.sql.Timestamp(System.currentTimeMillis())
                        : null,
                knowledgeStatus);
    }

    private String knowledgeStatusOf(String title) {
        return jdbc.queryForObject(
                "SELECT knowledge_status FROM incidents WHERE title = ?", String.class, title);
    }

    // --- Migración -------------------------------------------------------------------------

    @Test
    void migrationV4IsAppliedSuccessfully() {
        var v4 =
                java.util.Arrays.stream(flyway.info().applied())
                        .filter(m -> m.getVersion() != null && m.getVersion().getVersion().equals("4"))
                        .findFirst();

        assertThat(v4).isPresent();
        assertThat(v4.get().getState().isApplied()).isTrue();
        assertThat(v4.get().getDescription()).containsIgnoringCase("solution review");
    }

    @Test
    void knowledgeStatusColumnExistsAndIsNullable() {
        String nullable =
                jdbc.queryForObject(
                        "SELECT is_nullable FROM information_schema.columns"
                                + " WHERE table_name = 'incidents' AND column_name = 'knowledge_status'",
                        String.class);

        assertThat(nullable).isEqualTo("YES");
    }

    @Test
    void migrationConvertsExistingResolvedIncidentsByTheirIndexedFlag() throws Exception {
        // Se reconstruye el estado previo a V4: sin columna y con incidentes ya resueltos.
        jdbc.execute("ALTER TABLE incidents DROP COLUMN knowledge_status");
        jdbc.update(
                "INSERT INTO incidents (title, description, status, classification_status, type,"
                        + " priority, area, created_by, assigned_to, solution, indexed, closed_at)"
                        + " VALUES ('T66 resuelto indexado', 'd', 'RESOLVED', 'AI_CLASSIFIED', 'BUG',"
                        + " 'HIGH', 'APPLICATIONS', ?, ?, ?, TRUE, now()),"
                        + " ('T66 resuelto sin indexar', 'd', 'RESOLVED', 'AI_CLASSIFIED', 'BUG',"
                        + " 'HIGH', 'APPLICATIONS', ?, ?, ?, FALSE, now())",
                supervisorId,
                technicianId,
                SOLUTION,
                supervisorId,
                technicianId,
                SOLUTION);
        jdbc.update(
                "INSERT INTO incidents (title, description, status, classification_status, type,"
                        + " priority, area, created_by)"
                        + " VALUES ('T66 registrado', 'd', 'REGISTERED', 'PENDING', NULL, NULL, NULL, ?)",
                supervisorId);

        jdbc.execute(
                StreamUtils.copyToString(
                        new ClassPathResource(MIGRATION_SCRIPT).getInputStream(),
                        StandardCharsets.UTF_8));

        assertThat(knowledgeStatusOf("T66 resuelto indexado")).isEqualTo("INDEXED");
        assertThat(knowledgeStatusOf("T66 resuelto sin indexar")).isEqualTo("PENDING_REVIEW");
        assertThat(knowledgeStatusOf("T66 registrado")).isNull();
    }

    @Test
    void eventsAcceptTheSolutionRejectedAction() {
        insertRaw("T66 evento", "REGISTERED", false, null);
        Long incidentId =
                jdbc.queryForObject(
                        "SELECT id FROM incidents WHERE title = 'T66 evento'", Long.class);
        jdbc.update(
                "INSERT INTO incident_events (incident_id, action, performed_by)"
                        + " VALUES (?, 'SOLUTION_REJECTED', ?)",
                incidentId,
                supervisorId);

        Integer count =
                jdbc.queryForObject(
                        "SELECT count(*) FROM incident_events WHERE incident_id = ?"
                                + " AND action = 'SOLUTION_REJECTED'",
                        Integer.class,
                        incidentId);
        assertThat(count).isEqualTo(1);
    }

    // --- Restricciones ----------------------------------------------------------------------

    @Test
    void acceptsEachValidKnowledgeStatusOnResolvedIncidents() {
        insertRaw("T66 pendiente", "RESOLVED", false, "PENDING_REVIEW");
        insertRaw("T66 indexada", "RESOLVED", true, "INDEXED");
        insertRaw("T66 rechazada", "RESOLVED", false, "REJECTED");

        assertThat(knowledgeStatusOf("T66 pendiente")).isEqualTo("PENDING_REVIEW");
        assertThat(knowledgeStatusOf("T66 indexada")).isEqualTo("INDEXED");
        assertThat(knowledgeStatusOf("T66 rechazada")).isEqualTo("REJECTED");
    }

    @Test
    void resolvedIncidentWithoutKnowledgeStatusIsRejected() {
        assertThatThrownBy(() -> insertRaw("T66 sin estado", "RESOLVED", false, null))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void knowledgeStatusOnANonResolvedIncidentIsRejected() {
        assertThatThrownBy(() -> insertRaw("T66 en progreso", "IN_PROGRESS", false, "PENDING_REVIEW"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void unknownKnowledgeStatusValueIsRejected() {
        assertThatThrownBy(() -> insertRaw("T66 valor raro", "RESOLVED", false, "APPROVED"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void indexedTrueWithPendingReviewIsRejected() {
        assertThatThrownBy(() -> insertRaw("T66 incoherente", "RESOLVED", true, "PENDING_REVIEW"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void indexedTrueWithRejectedIsRejected() {
        assertThatThrownBy(() -> insertRaw("T66 rechazada indexada", "RESOLVED", true, "REJECTED"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void indexedStatusWithIndexedFalseIsRejected() {
        assertThatThrownBy(() -> insertRaw("T66 indexada falsa", "RESOLVED", false, "INDEXED"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
