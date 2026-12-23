package com.corporativoTI.SistemaInteligenteTI.incidents.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.corporativoTI.SistemaInteligenteTI.catalog.model.Area;
import com.corporativoTI.SistemaInteligenteTI.catalog.model.IncidentType;
import com.corporativoTI.SistemaInteligenteTI.catalog.model.Priority;
import com.corporativoTI.SistemaInteligenteTI.incidents.model.ClassificationStatus;
import com.corporativoTI.SistemaInteligenteTI.incidents.model.ClosureReason;
import com.corporativoTI.SistemaInteligenteTI.incidents.model.Incident;
import com.corporativoTI.SistemaInteligenteTI.incidents.model.IncidentStatus;
import com.corporativoTI.SistemaInteligenteTI.incidents.repository.IncidentRepository;
import com.corporativoTI.SistemaInteligenteTI.users.model.Role;
import com.corporativoTI.SistemaInteligenteTI.users.model.User;
import com.corporativoTI.SistemaInteligenteTI.users.repository.UserRepository;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * RF-16 (T-49): {@code GET /api/incidents/summary} entrega al supervisor los indicadores de acción
 * del Panel y la distribución por prioridad de los abiertos clasificados.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class IncidentSummaryControllerTest {

    private static final String USER_HEADER = "X-User-Id";

    private static final String SOLUTION = "Se reinició el servicio y se comprobó que responde.";

    private static final Instant NOW = Instant.parse("2031-03-15T15:00:00Z");

    private static final Instant YESTERDAY = NOW.minus(Duration.ofDays(1));

    @TestBean private Clock clock;

    static Clock clock() {
        return Clock.fixed(NOW, ZoneOffset.UTC);
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private IncidentRepository incidentRepository;

    private User supervisor;
    private User technician;

    @BeforeEach
    void setUp() {
        supervisor = userRepository.findByUsername("laura.supervisora").orElseThrow();
        User newTechnician = new User();
        newTechnician.setUsername("tecnico.t49");
        newTechnician.setFullName("Técnico T49");
        newTechnician.setRole(Role.TECHNICIAN);
        newTechnician.setArea(Area.APPLICATIONS);
        technician = userRepository.save(newTechnician);
    }

    /** Incidente clasificado y coherente con las restricciones de la base. */
    private Incident newIncident(IncidentStatus status, Priority priority) {
        Incident incident = new Incident();
        incident.setTitle("T49 incidente");
        incident.setDescription("Descripción de la prueba");
        incident.setStatus(status);
        incident.setCreatedBy(supervisor);
        incident.setCreatedAt(YESTERDAY);
        incident.setClassificationStatus(ClassificationStatus.AI_CLASSIFIED);
        incident.setType(IncidentType.BUG);
        incident.setPriority(priority);
        incident.setArea(Area.APPLICATIONS);
        return incident;
    }

    private void createRegistered(Priority priority) {
        incidentRepository.save(newIncident(IncidentStatus.REGISTERED, priority));
    }

    private void createPending() {
        Incident incident = newIncident(IncidentStatus.REGISTERED, null);
        incident.setClassificationStatus(ClassificationStatus.PENDING);
        incident.setType(null);
        incident.setArea(null);
        incidentRepository.save(incident);
    }

    private void createActive(IncidentStatus status, Priority priority) {
        Incident incident = newIncident(status, priority);
        incident.setAssignedTo(technician);
        incidentRepository.save(incident);
    }

    private void createResolved(Priority priority, boolean indexed) {
        Incident incident = newIncident(IncidentStatus.RESOLVED, priority);
        incident.setAssignedTo(technician);
        incident.setSolution(SOLUTION);
        incident.setClosedAt(YESTERDAY);
        incident.setIndexed(indexed);
        incidentRepository.save(incident);
    }

    private void createRejected(Priority priority) {
        Incident incident = newIncident(IncidentStatus.RESOLVED, priority);
        incident.setAssignedTo(technician);
        incident.setSolution(SOLUTION);
        incident.setClosedAt(YESTERDAY);
        incident.markSolutionRejected();
        incidentRepository.save(incident);
    }

    private void createClosedWithoutSolution(Priority priority) {
        Incident incident = newIncident(IncidentStatus.CLOSED_WITHOUT_SOLUTION, priority);
        incident.setAssignedTo(technician);
        incident.setClosureReason(ClosureReason.DUPLICATE);
        incident.setClosedAt(YESTERDAY);
        incidentRepository.save(incident);
    }

    private String summary() throws Exception {
        return mockMvc.perform(get("/api/incidents/summary").header(USER_HEADER, supervisor.getId()))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
    }

    private Map<String, Integer> section(String name) throws Exception {
        Map<String, Integer> values = JsonPath.read(summary(), "$." + name);
        return new LinkedHashMap<>(values);
    }

    /**
     * Lo que ha cambiado un bloque del resumen desde {@code before}: cuenta todos los incidentes,
     * así que la prueba no depende de los datos que ya tenga la base.
     */
    private Map<String, Integer> changeSince(String name, Map<String, Integer> before)
            throws Exception {
        Map<String, Integer> change = section(name);
        change.replaceAll((key, value) -> value - before.get(key));
        return change;
    }

    private static Map<String, Integer> actionCounts(
            int unassigned, int highPriorityOpen, int pendingClassification, int pendingReview) {
        return Map.of(
                "unassigned", unassigned,
                "highPriorityOpen", highPriorityOpen,
                "pendingClassification", pendingClassification,
                "pendingReview", pendingReview);
    }

    private static Map<String, Integer> distribution(int high, int medium, int low) {
        return Map.of("HIGH", high, "MEDIUM", medium, "LOW", low);
    }

    @Test
    void unassignedCountsOnlyRegisteredAndClassified() throws Exception {
        Map<String, Integer> before = section("actionCounts");

        createRegistered(Priority.LOW);
        createRegistered(Priority.MEDIUM);
        createPending();
        createActive(IncidentStatus.ASSIGNED, Priority.LOW);

        assertEquals(actionCounts(2, 0, 1, 0), changeSince("actionCounts", before));
    }

    @Test
    void highPriorityOpenIgnoresFinishedIncidentsAndOtherPriorities() throws Exception {
        Map<String, Integer> before = section("actionCounts");

        createRegistered(Priority.HIGH);
        createActive(IncidentStatus.ASSIGNED, Priority.HIGH);
        createActive(IncidentStatus.IN_PROGRESS, Priority.HIGH);
        createActive(IncidentStatus.IN_PROGRESS, Priority.MEDIUM);
        createResolved(Priority.HIGH, true);
        createClosedWithoutSolution(Priority.HIGH);

        assertEquals(actionCounts(1, 3, 0, 0), changeSince("actionCounts", before));
    }

    @Test
    void pendingReviewCountsOnlyResolvedWithTheSolutionAwaitingTheSupervisor() throws Exception {
        Map<String, Integer> before = section("actionCounts");

        createResolved(Priority.LOW, false);
        createResolved(Priority.LOW, false);
        // Ya decididas: indexada y rechazada no son una tarea pendiente.
        createResolved(Priority.LOW, true);
        createRejected(Priority.LOW);
        // Cerrado sin solución: nunca se indexa y no es una tarea pendiente.
        createClosedWithoutSolution(Priority.LOW);

        assertEquals(actionCounts(0, 0, 0, 2), changeSince("actionCounts", before));
    }

    @Test
    void priorityDistributionCountsOpenClassifiedIncidents() throws Exception {
        Map<String, Integer> before = section("priorityDistribution");

        createRegistered(Priority.HIGH);
        createRegistered(Priority.MEDIUM);
        createActive(IncidentStatus.ASSIGNED, Priority.MEDIUM);
        createActive(IncidentStatus.IN_PROGRESS, Priority.LOW);
        createActive(IncidentStatus.IN_PROGRESS, Priority.LOW);
        createActive(IncidentStatus.ASSIGNED, Priority.LOW);
        // Fuera: pendiente de clasificación, resuelto y cerrado sin solución.
        createPending();
        createResolved(Priority.HIGH, true);
        createClosedWithoutSolution(Priority.MEDIUM);

        assertEquals(distribution(1, 2, 3), changeSince("priorityDistribution", before));
    }

    @Test
    void responseCarriesTheServerTimeAndTheAgreedFields() throws Exception {
        String body = summary();

        assertEquals(NOW.toString(), JsonPath.<String>read(body, "$.generatedAt"));
        Map<String, Object> actionCounts = JsonPath.read(body, "$.actionCounts");
        assertEquals(
                Set.of("unassigned", "highPriorityOpen", "pendingClassification", "pendingReview"),
                actionCounts.keySet());
        Map<String, Object> distribution = JsonPath.read(body, "$.priorityDistribution");
        assertEquals(Set.of("HIGH", "MEDIUM", "LOW"), distribution.keySet());
    }

    @Test
    void technicianIsRejectedWithAMessageInSpanish() throws Exception {
        mockMvc.perform(get("/api/incidents/summary").header(USER_HEADER, technician.getId()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN_ROLE"))
                .andExpect(
                        jsonPath("$.message")
                                .value("Esta acción solo la puede realizar un supervisor."))
                .andExpect(jsonPath("$.actionCounts").doesNotExist());
    }

    @Test
    void withoutActiveUserItIsRejected() throws Exception {
        mockMvc.perform(get("/api/incidents/summary"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").exists());
    }
}
