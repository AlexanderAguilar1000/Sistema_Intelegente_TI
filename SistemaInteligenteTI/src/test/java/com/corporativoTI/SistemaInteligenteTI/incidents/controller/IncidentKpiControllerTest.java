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
import java.time.ZoneId;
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
 * RF-15 (T-48): {@code GET /api/incidents/kpis} calcula en el servidor los indicadores de volumen,
 * según el rol del usuario activo y con la hora de un reloj fijo.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class IncidentKpiControllerTest {

    private static final String USER_HEADER = "X-User-Id";

    private static final String SOLUTION = "Se reinició el servicio y se comprobó que responde.";

    /** Zona a cinco horas de UTC: el mes en curso se cuenta en la zona del reloj del servidor. */
    private static final ZoneId ZONE = ZoneId.of("America/Lima");

    /** 15 de marzo de 2031 a las 10:00 en la zona del reloj. */
    private static final Instant NOW = Instant.parse("2031-03-15T15:00:00Z");

    private static final Instant MONTH_START = Instant.parse("2031-03-01T05:00:00Z");
    private static final Instant NEXT_MONTH_START = Instant.parse("2031-04-01T05:00:00Z");

    private static final Instant YESTERDAY = NOW.minus(Duration.ofDays(1));
    private static final Instant LAST_MONTH = Instant.parse("2031-02-10T15:00:00Z");

    @TestBean private Clock clock;

    static Clock clock() {
        return Clock.fixed(NOW, ZONE);
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private IncidentRepository incidentRepository;

    private User supervisor;
    private User technicianA;
    private User technicianB;

    @BeforeEach
    void setUp() {
        supervisor = userRepository.findByUsername("laura.supervisora").orElseThrow();
        technicianA = createTechnician("tecnico.t48.a");
        technicianB = createTechnician("tecnico.t48.b");
    }

    private User createTechnician(String username) {
        User technician = new User();
        technician.setUsername(username);
        technician.setFullName("Técnico " + username);
        technician.setRole(Role.TECHNICIAN);
        technician.setArea(Area.APPLICATIONS);
        return userRepository.save(technician);
    }

    /** Incidente clasificado y coherente con las restricciones de la base. */
    private Incident newIncident(IncidentStatus status, Priority priority, Instant createdAt) {
        Incident incident = new Incident();
        incident.setTitle("T48 incidente");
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

    private void createRegistered(Instant createdAt) {
        incidentRepository.save(newIncident(IncidentStatus.REGISTERED, Priority.LOW, createdAt));
    }

    private void createPending(Instant createdAt) {
        Incident incident = newIncident(IncidentStatus.REGISTERED, null, createdAt);
        incident.setClassificationStatus(ClassificationStatus.PENDING);
        incident.setType(null);
        incident.setArea(null);
        incidentRepository.save(incident);
    }

    private void createActive(
            IncidentStatus status, User technician, Priority priority, Instant createdAt) {
        Incident incident = newIncident(status, priority, createdAt);
        incident.setAssignedTo(technician);
        incidentRepository.save(incident);
    }

    private void createResolved(User technician, Instant createdAt, Instant resolvedAt) {
        Incident incident = newIncident(IncidentStatus.RESOLVED, Priority.HIGH, createdAt);
        incident.setAssignedTo(technician);
        incident.setSolution(SOLUTION);
        incident.setClosedAt(resolvedAt);
        incidentRepository.save(incident);
    }

    private void createClosedWithoutSolution(User technician, Instant createdAt, Instant closedAt) {
        Incident incident =
                newIncident(IncidentStatus.CLOSED_WITHOUT_SOLUTION, Priority.HIGH, createdAt);
        incident.setAssignedTo(technician);
        incident.setClosureReason(ClosureReason.DUPLICATE);
        incident.setClosedAt(closedAt);
        incidentRepository.save(incident);
    }

    private String kpisOf(User actor) throws Exception {
        return mockMvc.perform(get("/api/incidents/kpis").header(USER_HEADER, actor.getId()))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
    }

    /** Valores numéricos de la respuesta, sin el rol. */
    private Map<String, Integer> countsOf(User actor) throws Exception {
        Map<String, Object> body = JsonPath.read(kpisOf(actor), "$");
        Map<String, Integer> counts = new LinkedHashMap<>();
        body.forEach(
                (name, value) -> {
                    if (value instanceof Number number) {
                        counts.put(name, number.intValue());
                    }
                });
        return counts;
    }

    /**
     * Lo que han cambiado los indicadores del supervisor desde {@code before}: cuentan todos los
     * incidentes, así que la prueba no depende de los datos que ya tenga la base.
     */
    private Map<String, Integer> supervisorChangeSince(Map<String, Integer> before)
            throws Exception {
        Map<String, Integer> change = countsOf(supervisor);
        change.replaceAll((name, value) -> value - before.get(name));
        return change;
    }

    private static Map<String, Integer> supervisorCounts(
            int open,
            int openLast7Days,
            int inProgress,
            int inProgressHighPriority,
            int resolvedThisMonth,
            int pendingClassification) {
        return Map.of(
                "open", open,
                "openLast7Days", openLast7Days,
                "inProgress", inProgress,
                "inProgressHighPriority", inProgressHighPriority,
                "resolvedThisMonth", resolvedThisMonth,
                "pendingClassification", pendingClassification);
    }

    @Test
    void supervisorGetsTheVolumeOfEveryIncident() throws Exception {
        Map<String, Integer> before = countsOf(supervisor);

        createRegistered(YESTERDAY);
        createPending(LAST_MONTH);
        createActive(IncidentStatus.ASSIGNED, technicianA, Priority.HIGH, YESTERDAY);
        createActive(IncidentStatus.IN_PROGRESS, technicianA, Priority.HIGH, LAST_MONTH);
        createActive(IncidentStatus.IN_PROGRESS, technicianB, Priority.LOW, LAST_MONTH);
        createResolved(technicianB, YESTERDAY, YESTERDAY);
        createClosedWithoutSolution(technicianA, YESTERDAY, YESTERDAY);

        assertEquals(supervisorCounts(5, 2, 2, 1, 1, 1), supervisorChangeSince(before));
    }

    @Test
    void supervisorResponseHasExactlyTheAgreedFields() throws Exception {
        String body = kpisOf(supervisor);

        assertEquals("SUPERVISOR", JsonPath.<String>read(body, "$.role"));
        Map<String, Object> fields = JsonPath.read(body, "$");
        assertEquals(
                Set.of(
                        "role",
                        "open",
                        "openLast7Days",
                        "inProgress",
                        "inProgressHighPriority",
                        "resolvedThisMonth",
                        "pendingClassification"),
                fields.keySet());
    }

    @Test
    void openLast7DaysCountsOnlyOpenIncidentsCreatedInThatWindow() throws Exception {
        Map<String, Integer> before = countsOf(supervisor);
        Instant weekAgo = NOW.minus(Duration.ofDays(7));

        createRegistered(weekAgo);
        createRegistered(weekAgo.minusSeconds(1));
        // Reciente pero ya cerrado: no está abierto.
        createResolved(technicianA, YESTERDAY, YESTERDAY);

        assertEquals(supervisorCounts(2, 1, 0, 0, 1, 0), supervisorChangeSince(before));
    }

    @Test
    void incidentCreatedLastMonthAndResolvedThisMonthCounts() throws Exception {
        Map<String, Integer> before = countsOf(supervisor);

        createResolved(technicianA, LAST_MONTH, YESTERDAY);

        assertEquals(supervisorCounts(0, 0, 0, 0, 1, 0), supervisorChangeSince(before));
        assertEquals(1, countsOf(technicianA).get("resolvedThisMonth"));
    }

    @Test
    void resolvedThisMonthGoesFromTheFirstToTheLastInstantOfTheServerMonth() throws Exception {
        createResolved(technicianA, LAST_MONTH, MONTH_START.minusSeconds(1));
        createResolved(technicianA, LAST_MONTH, MONTH_START);
        createResolved(technicianA, LAST_MONTH, NEXT_MONTH_START.minusSeconds(1));
        createResolved(technicianA, LAST_MONTH, NEXT_MONTH_START);
        // Mismo mes de otro año.
        createResolved(technicianA, LAST_MONTH, Instant.parse("2030-03-15T15:00:00Z"));

        assertEquals(2, countsOf(technicianA).get("resolvedThisMonth"));
    }

    @Test
    void closingWithoutSolutionIsNotResolving() throws Exception {
        Map<String, Integer> before = countsOf(supervisor);

        createClosedWithoutSolution(technicianA, YESTERDAY, YESTERDAY);

        assertEquals(supervisorCounts(0, 0, 0, 0, 0, 0), supervisorChangeSince(before));
        assertEquals(0, countsOf(technicianA).get("resolvedThisMonth"));
    }

    @Test
    void technicianOnlyCountsItsOwnIncidents() throws Exception {
        createActive(IncidentStatus.ASSIGNED, technicianA, Priority.HIGH, YESTERDAY);
        createActive(IncidentStatus.ASSIGNED, technicianA, Priority.LOW, LAST_MONTH);
        createActive(IncidentStatus.IN_PROGRESS, technicianA, Priority.LOW, YESTERDAY);
        createResolved(technicianA, LAST_MONTH, YESTERDAY);
        createResolved(technicianA, LAST_MONTH, LAST_MONTH);
        createClosedWithoutSolution(technicianA, YESTERDAY, YESTERDAY);

        createActive(IncidentStatus.ASSIGNED, technicianB, Priority.LOW, YESTERDAY);
        createActive(IncidentStatus.IN_PROGRESS, technicianB, Priority.LOW, YESTERDAY);
        createResolved(technicianB, YESTERDAY, YESTERDAY);
        createRegistered(YESTERDAY);
        createPending(YESTERDAY);

        assertEquals(
                Map.of("toStart", 2, "inProgress", 1, "resolvedThisMonth", 1),
                countsOf(technicianA));
    }

    @Test
    void technicianResponseHasNoSupervisorFields() throws Exception {
        mockMvc.perform(get("/api/incidents/kpis").header(USER_HEADER, technicianA.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("TECHNICIAN"))
                .andExpect(jsonPath("$.toStart").value(0))
                .andExpect(jsonPath("$.inProgress").value(0))
                .andExpect(jsonPath("$.resolvedThisMonth").value(0))
                .andExpect(jsonPath("$.open").doesNotExist())
                .andExpect(jsonPath("$.openLast7Days").doesNotExist())
                .andExpect(jsonPath("$.inProgressHighPriority").doesNotExist())
                .andExpect(jsonPath("$.pendingClassification").doesNotExist());
    }

    @Test
    void withoutActiveUserItIsRejected() throws Exception {
        mockMvc.perform(get("/api/incidents/kpis"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").exists());
    }
}
