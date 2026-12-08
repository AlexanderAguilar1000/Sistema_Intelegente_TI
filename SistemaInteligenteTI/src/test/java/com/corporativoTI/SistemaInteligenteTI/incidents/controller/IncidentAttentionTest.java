package com.corporativoTI.SistemaInteligenteTI.incidents.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.corporativoTI.SistemaInteligenteTI.catalog.model.Area;
import com.corporativoTI.SistemaInteligenteTI.catalog.model.IncidentType;
import com.corporativoTI.SistemaInteligenteTI.catalog.model.Priority;
import com.corporativoTI.SistemaInteligenteTI.incidents.model.ClassificationStatus;
import com.corporativoTI.SistemaInteligenteTI.incidents.model.ClosureReason;
import com.corporativoTI.SistemaInteligenteTI.incidents.model.Incident;
import com.corporativoTI.SistemaInteligenteTI.incidents.model.IncidentStatus;
import com.corporativoTI.SistemaInteligenteTI.incidents.model.WaitThresholds;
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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * RF-16 (T-50): el resumen del Panel incluye la lista "Requiere atención", con los umbrales de
 * espera por prioridad.
 *
 * <p>El reloj se fija en el año 2000: los incidentes reales de la base son posteriores y nunca
 * superan un umbral. Solo los pendientes de clasificación reales pueden aparecer, siempre detrás de
 * los sembrados aquí, así que la prueba mira únicamente los suyos y compara el total por diferencia.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class IncidentAttentionTest {

    private static final String USER_HEADER = "X-User-Id";

    private static final String SOLUTION = "Se reinició el servicio y se comprobó que responde.";

    private static final Instant NOW = Instant.parse("2000-01-15T12:00:00Z");

    @TestBean private Clock clock;

    static Clock clock() {
        return Clock.fixed(NOW, ZoneOffset.UTC);
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private IncidentRepository incidentRepository;
    @Autowired private WaitThresholds waitThresholds;

    private final Set<Long> seeded = new java.util.HashSet<>();

    private User supervisor;
    private User technicianA;
    private User technicianB;
    private int totalBefore;

    @BeforeEach
    void setUp() throws Exception {
        supervisor = userRepository.findByUsername("laura.supervisora").orElseThrow();
        technicianA = createTechnician("tecnico.t50.a");
        technicianB = createTechnician("tecnico.t50.b");
        seeded.clear();
        totalBefore = total();
    }

    private User createTechnician(String username) {
        User technician = new User();
        technician.setUsername(username);
        technician.setFullName("Técnico " + username);
        technician.setRole(Role.TECHNICIAN);
        technician.setArea(Area.APPLICATIONS);
        return userRepository.save(technician);
    }

    private static Instant ago(Duration duration) {
        return NOW.minus(duration);
    }

    private static Instant hoursAgo(long hours) {
        return ago(Duration.ofHours(hours));
    }

    private Incident newIncident(IncidentStatus status, Priority priority, Instant createdAt) {
        Incident incident = new Incident();
        incident.setTitle("T50 incidente");
        incident.setDescription("Descripción de la prueba");
        incident.setStatus(status);
        incident.setCreatedBy(supervisor);
        incident.setCreatedAt(createdAt);
        incident.setClassificationStatus(ClassificationStatus.AI_CLASSIFIED);
        incident.setType(IncidentType.BUG);
        incident.setPriority(priority);
        incident.setArea(Area.APPLICATIONS);
        return incident;
    }

    private Incident save(Incident incident) {
        Incident saved = incidentRepository.saveAndFlush(incident);
        seeded.add(saved.getId());
        return saved;
    }

    private Incident unassigned(Priority priority, Instant createdAt) {
        return save(newIncident(IncidentStatus.REGISTERED, priority, createdAt));
    }

    private Incident pending(Instant createdAt) {
        Incident incident = newIncident(IncidentStatus.REGISTERED, null, createdAt);
        incident.setClassificationStatus(ClassificationStatus.PENDING);
        incident.setType(null);
        incident.setArea(null);
        return save(incident);
    }

    private Incident active(
            IncidentStatus status, Priority priority, Instant createdAt, Instant assignedAt) {
        Incident incident = newIncident(status, priority, createdAt);
        incident.setAssignedTo(technicianA);
        incident.setAssignedAt(assignedAt);
        return save(incident);
    }

    private String summary() throws Exception {
        return mockMvc.perform(get("/api/incidents/summary").header(USER_HEADER, supervisor.getId()))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
    }

    private int total() throws Exception {
        return JsonPath.read(summary(), "$.attention.total");
    }

    private int newAlerts() throws Exception {
        return total() - totalBefore;
    }

    private static long idOf(Map<String, Object> item) {
        return ((Number) item.get("id")).longValue();
    }

    /** Alertas de los incidentes sembrados, en el orden en que las entrega el resumen. */
    private List<Map<String, Object>> alerts() throws Exception {
        List<Map<String, Object>> items = JsonPath.read(summary(), "$.attention.items");
        List<Map<String, Object>> own = new ArrayList<>(items);
        own.removeIf(item -> !seeded.contains(idOf(item)));
        return own;
    }

    private List<Long> alertIds() throws Exception {
        return alerts().stream().map(IncidentAttentionTest::idOf).toList();
    }

    private static Map<String, Object> alert(
            Incident incident, String priority, String reason, int waitingHours) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", incident.getId().intValue());
        item.put("code", "INC-%d-%04d".formatted(
                incident.getCreatedAt().atZone(ZoneOffset.UTC).getYear(), incident.getId()));
        item.put("title", "T50 incidente");
        item.put("priority", priority);
        item.put("reason", reason);
        item.put("waitingHours", waitingHours);
        return item;
    }

    @Test
    void thresholdsComeFromConfiguration() {
        assertEquals(Duration.ofHours(4), waitThresholds.of(Priority.HIGH));
        assertEquals(Duration.ofHours(24), waitThresholds.of(Priority.MEDIUM));
        assertEquals(Duration.ofHours(72), waitThresholds.of(Priority.LOW));
    }

    @Test
    void eachAlertCarriesItsReasonAndWholeHoursOfWaiting() throws Exception {
        Incident notAssigned = unassigned(Priority.HIGH, ago(Duration.ofMinutes(5 * 60 + 59)));
        Incident notStarted =
                active(IncidentStatus.ASSIGNED, Priority.MEDIUM, hoursAgo(100), hoursAgo(30));
        Incident notClassified = pending(hoursAgo(1));

        assertEquals(
                List.of(
                        alert(notAssigned, "HIGH", "UNASSIGNED", 5),
                        alert(notStarted, "MEDIUM", "NOT_STARTED", 30),
                        alert(notClassified, null, "PENDING_CLASSIFICATION", 1)),
                alerts());
        assertEquals(3, newAlerts());
    }

    @ParameterizedTest
    @CsvSource({"HIGH, 4", "MEDIUM, 24", "LOW, 72"})
    void unassignedAlertsOnlyAboveItsThreshold(Priority priority, long hours) throws Exception {
        Duration threshold = Duration.ofHours(hours);
        unassigned(priority, ago(threshold.minusSeconds(1)));
        unassigned(priority, ago(threshold));
        Incident overdue = unassigned(priority, ago(threshold.plusSeconds(1)));

        assertEquals(List.of(overdue.getId()), alertIds());
        assertEquals(1, newAlerts());
    }

    @ParameterizedTest
    @CsvSource({"HIGH, 4", "MEDIUM, 24", "LOW, 72"})
    void notStartedAlertsOnlyAboveItsThresholdSinceAssignment(Priority priority, long hours)
            throws Exception {
        Duration threshold = Duration.ofHours(hours);
        Instant longAgo = hoursAgo(500);
        active(IncidentStatus.ASSIGNED, priority, longAgo, ago(threshold.minusSeconds(1)));
        active(IncidentStatus.ASSIGNED, priority, longAgo, ago(threshold));
        Incident overdue =
                active(IncidentStatus.ASSIGNED, priority, longAgo, ago(threshold.plusSeconds(1)));

        assertEquals(List.of(overdue.getId()), alertIds());
        assertEquals(1, newAlerts());
    }

    @Test
    void pendingClassificationAlertsWithoutAnyThreshold() throws Exception {
        Incident justRegistered = pending(NOW);

        assertEquals(1, newAlerts());
        // Los pendientes reales de la base, si los hay, son posteriores y van detrás.
        assertEquals(
                alert(justRegistered, null, "PENDING_CLASSIFICATION", 0), alerts().get(0));
    }

    @Test
    void startedAndFinishedIncidentsNeverAlert() throws Exception {
        active(IncidentStatus.IN_PROGRESS, Priority.HIGH, hoursAgo(500), hoursAgo(400));

        Incident resolved = newIncident(IncidentStatus.RESOLVED, Priority.HIGH, hoursAgo(500));
        resolved.setAssignedTo(technicianA);
        resolved.setAssignedAt(hoursAgo(400));
        resolved.setSolution(SOLUTION);
        resolved.setClosedAt(hoursAgo(1));
        save(resolved);

        Incident closed =
                newIncident(IncidentStatus.CLOSED_WITHOUT_SOLUTION, Priority.HIGH, hoursAgo(500));
        closed.setAssignedTo(technicianA);
        closed.setAssignedAt(hoursAgo(400));
        closed.setClosureReason(ClosureReason.DUPLICATE);
        closed.setClosedAt(hoursAgo(1));
        save(closed);

        assertEquals(List.of(), alertIds());
        assertEquals(0, newAlerts());
    }

    @Test
    void alertsAreSortedByPriorityThenByLongestWait() throws Exception {
        Incident oldPending = pending(hoursAgo(900));
        Incident low = unassigned(Priority.LOW, hoursAgo(800));
        Incident medium = unassigned(Priority.MEDIUM, hoursAgo(700));
        Incident highShorter = unassigned(Priority.HIGH, hoursAgo(10));
        // Creado antes que ninguno, pero su espera cuenta desde la asignación.
        Incident highLonger =
                active(IncidentStatus.ASSIGNED, Priority.HIGH, hoursAgo(999), hoursAgo(20));

        assertEquals(
                List.of(
                        highLonger.getId(),
                        highShorter.getId(),
                        medium.getId(),
                        low.getId(),
                        oldPending.getId()),
                alertIds());
    }

    @Test
    void showsAtMostFiveButCountsEveryAlert() throws Exception {
        pending(hoursAgo(900));
        pending(hoursAgo(800));
        List<Long> expected = new ArrayList<>();
        for (long hours = 16; hours > 10; hours--) {
            expected.add(unassigned(Priority.HIGH, hoursAgo(hours)).getId());
        }

        assertEquals(expected.subList(0, 5), alertIds());
        assertEquals(8, newAlerts());
    }

    @Test
    void afterReassignmentTheWaitCountsFromTheNewAssignment() throws Exception {
        Incident incident =
                active(IncidentStatus.ASSIGNED, Priority.HIGH, hoursAgo(100), hoursAgo(50));
        assertEquals(List.of(incident.getId()), alertIds());

        mockMvc.perform(
                        put("/api/incidents/{id}/assignment", incident.getId())
                                .header(USER_HEADER, supervisor.getId())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"technicianId\": " + technicianB.getId() + "}"))
                .andExpect(status().isOk());

        assertEquals(
                NOW, incidentRepository.findById(incident.getId()).orElseThrow().getAssignedAt());
        assertEquals(List.of(), alertIds());
        assertEquals(0, newAlerts());
    }
}
