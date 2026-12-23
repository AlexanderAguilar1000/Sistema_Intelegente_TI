package com.corporativoTI.SistemaInteligenteTI.incidents.controller;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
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
import com.corporativoTI.SistemaInteligenteTI.incidents.model.KnowledgeStatus;
import com.corporativoTI.SistemaInteligenteTI.incidents.repository.IncidentRepository;
import com.corporativoTI.SistemaInteligenteTI.users.model.Role;
import com.corporativoTI.SistemaInteligenteTI.users.model.User;
import com.corporativoTI.SistemaInteligenteTI.users.repository.UserRepository;
import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.function.Predicate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/**
 * RF-8 (T-47): {@code GET /api/incidents} filtra en el servidor por estado, pendientes de
 * clasificación, sin asignar, sin indexar y texto en el título o el código. Los filtros se combinan
 * entre sí y con la prioridad, antes de paginar y dentro de lo que el usuario puede ver.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class IncidentListFilterTest {

    private static final String USER_HEADER = "X-User-Id";

    private static final String SOLUTION = "Se reinició el servicio y se comprobó que responde.";

    /**
     * Fecha futura: los incidentes de la prueba son los más recientes y entran en la primera página
     * aunque la base ya tenga datos.
     */
    private static final Instant CREATED_AT =
            Instant.now().plus(365, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private IncidentRepository incidentRepository;
    @Autowired private JdbcTemplate jdbcTemplate;

    private User supervisor;
    private User technicianA;
    private User technicianB;

    @BeforeEach
    void setUp() {
        supervisor = userRepository.findByUsername("laura.supervisora").orElseThrow();
        technicianA = createTechnician("tecnico.t47.a");
        technicianB = createTechnician("tecnico.t47.b");
    }

    private User createTechnician(String username) {
        User technician = new User();
        technician.setUsername(username);
        technician.setFullName("Técnico " + username);
        technician.setRole(Role.TECHNICIAN);
        technician.setArea(Area.APPLICATIONS);
        return userRepository.save(technician);
    }

    /** Incidente coherente con las restricciones de la base; sin prioridad queda pendiente. */
    private Incident newIncident(
            String title, IncidentStatus status, User assignedTo, Priority priority) {
        Incident incident = new Incident();
        incident.setTitle(title);
        incident.setDescription("Descripción de la prueba");
        incident.setStatus(status);
        incident.setCreatedBy(supervisor);
        incident.setAssignedTo(assignedTo);
        incident.setCreatedAt(CREATED_AT);
        if (priority == null) {
            incident.setClassificationStatus(ClassificationStatus.PENDING);
        } else {
            incident.setClassificationStatus(ClassificationStatus.AI_CLASSIFIED);
            incident.setType(IncidentType.BUG);
            incident.setPriority(priority);
            incident.setArea(Area.APPLICATIONS);
        }
        if (status == IncidentStatus.RESOLVED) {
            incident.setSolution(SOLUTION);
            incident.setClosedAt(CREATED_AT);
        }
        if (status == IncidentStatus.CLOSED_WITHOUT_SOLUTION) {
            incident.setClosureReason(ClosureReason.DUPLICATE);
            incident.setClosedAt(CREATED_AT);
        }
        return incident;
    }

    private Incident create(String title, IncidentStatus status, User assignedTo, Priority priority) {
        return incidentRepository.save(newIncident(title, status, assignedTo, priority));
    }

    private Incident createResolved(String title, boolean indexed, Priority priority) {
        Incident incident = newIncident(title, IncidentStatus.RESOLVED, technicianA, priority);
        incident.setIndexed(indexed);
        return incidentRepository.save(incident);
    }

    private Incident createRejected(String title, Priority priority) {
        Incident incident = newIncident(title, IncidentStatus.RESOLVED, technicianA, priority);
        incident.markSolutionRejected();
        return incidentRepository.save(incident);
    }

    /** Código visible del incidente, tal como lo muestra la interfaz. */
    private static String codeOf(long id) {
        int year = CREATED_AT.atZone(ZoneId.systemDefault()).getYear();
        return "INC-%d-%04d".formatted(year, id);
    }

    private int countInDatabase(Predicate<Incident> condition) {
        return (int) incidentRepository.findAll().stream().filter(condition).count();
    }

    /** Lista como {@code actor}; los parámetros se pasan en pares nombre, valor. */
    private ResultActions listAs(User actor, String... params) throws Exception {
        var request = get("/api/incidents").header(USER_HEADER, actor.getId()).param("size", "100");
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        return mockMvc.perform(request);
    }

    @Test
    void filtersByStatus() throws Exception {
        create("T47 en progreso", IncidentStatus.IN_PROGRESS, technicianA, Priority.HIGH);
        create("T47 asignado", IncidentStatus.ASSIGNED, technicianA, Priority.HIGH);

        listAs(supervisor, "status", "IN_PROGRESS")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incidents[*].title", hasItem("T47 en progreso")))
                .andExpect(jsonPath("$.incidents[*].title", not(hasItem("T47 asignado"))))
                .andExpect(jsonPath("$.incidents[*].status", everyItem(is("IN_PROGRESS"))))
                .andExpect(
                        jsonPath("$.totalElements")
                                .value(
                                        countInDatabase(
                                                i -> i.getStatus() == IncidentStatus.IN_PROGRESS)));
    }

    @Test
    void filtersPendingClassification() throws Exception {
        create("T47 pendiente", IncidentStatus.REGISTERED, null, null);
        create("T47 clasificado", IncidentStatus.REGISTERED, null, Priority.LOW);

        listAs(supervisor, "classification", "PENDING")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incidents[*].title", hasItem("T47 pendiente")))
                .andExpect(jsonPath("$.incidents[*].title", not(hasItem("T47 clasificado"))))
                .andExpect(jsonPath("$.incidents[*].classificationStatus", everyItem(is("PENDING"))))
                .andExpect(
                        jsonPath("$.totalElements")
                                .value(
                                        countInDatabase(
                                                i ->
                                                        i.getClassificationStatus()
                                                                == ClassificationStatus.PENDING)));
    }

    @Test
    void unassignedMeansRegisteredAndAlreadyClassified() throws Exception {
        create("T47 sin asignar", IncidentStatus.REGISTERED, null, Priority.LOW);
        create("T47 pendiente", IncidentStatus.REGISTERED, null, null);
        create("T47 asignado", IncidentStatus.ASSIGNED, technicianA, Priority.LOW);

        listAs(supervisor, "unassigned", "true")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incidents[*].title", hasItem("T47 sin asignar")))
                .andExpect(jsonPath("$.incidents[*].title", not(hasItem("T47 pendiente"))))
                .andExpect(jsonPath("$.incidents[*].title", not(hasItem("T47 asignado"))))
                .andExpect(
                        jsonPath("$.totalElements")
                                .value(
                                        countInDatabase(
                                                i ->
                                                        i.getStatus() == IncidentStatus.REGISTERED
                                                                && i.getClassificationStatus()
                                                                        != ClassificationStatus
                                                                                .PENDING)));
    }

    @Test
    void pendingReviewMeansResolvedWithTheSolutionAwaitingTheSupervisor() throws Exception {
        createResolved("T70 por revisar", false, Priority.LOW);
        createResolved("T70 indexada", true, Priority.LOW);
        createRejected("T70 rechazada", Priority.LOW);
        create(
                "T70 cerrado sin solución",
                IncidentStatus.CLOSED_WITHOUT_SOLUTION,
                technicianA,
                Priority.LOW);

        listAs(supervisor, "pendingReview", "true")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incidents[*].title", hasItem("T70 por revisar")))
                .andExpect(jsonPath("$.incidents[*].title", not(hasItem("T70 indexada"))))
                .andExpect(jsonPath("$.incidents[*].title", not(hasItem("T70 rechazada"))))
                .andExpect(
                        jsonPath("$.incidents[*].title", not(hasItem("T70 cerrado sin solución"))))
                .andExpect(
                        jsonPath("$.totalElements")
                                .value(
                                        countInDatabase(
                                                i ->
                                                        i.getStatus() == IncidentStatus.RESOLVED
                                                                && i.getKnowledgeStatus()
                                                                        == KnowledgeStatus
                                                                                .PENDING_REVIEW)));
    }

    @Test
    void technicianPendingReviewFilterStaysWithinItsOwnIncidents() throws Exception {
        createResolved("T70 mía por revisar", false, Priority.LOW);
        Incident other = newIncident("T70 ajena", IncidentStatus.RESOLVED, technicianB, Priority.LOW);
        incidentRepository.save(other);

        listAs(technicianA, "pendingReview", "true")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incidents[*].title", contains("T70 mía por revisar")));
    }

    @Test
    void openMeansNotResolvedNorClosedWhetherAssignedOrNot() throws Exception {
        create("T56 registrado", IncidentStatus.REGISTERED, null, Priority.LOW);
        create("T56 pendiente", IncidentStatus.REGISTERED, null, null);
        create("T56 asignado", IncidentStatus.ASSIGNED, technicianA, Priority.LOW);
        create("T56 en progreso", IncidentStatus.IN_PROGRESS, technicianA, Priority.LOW);
        createResolved("T56 resuelto", true, Priority.LOW);
        create(
                "T56 cerrado",
                IncidentStatus.CLOSED_WITHOUT_SOLUTION,
                technicianA,
                Priority.LOW);

        listAs(supervisor, "open", "true")
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath(
                                "$.incidents[*].title",
                                hasItems(
                                        "T56 registrado",
                                        "T56 pendiente",
                                        "T56 asignado",
                                        "T56 en progreso")))
                .andExpect(jsonPath("$.incidents[*].title", not(hasItem("T56 resuelto"))))
                .andExpect(jsonPath("$.incidents[*].title", not(hasItem("T56 cerrado"))))
                .andExpect(
                        jsonPath("$.totalElements")
                                .value(
                                        countInDatabase(
                                                i ->
                                                        i.getStatus() != IncidentStatus.RESOLVED
                                                                && i.getStatus()
                                                                        != IncidentStatus
                                                                                .CLOSED_WITHOUT_SOLUTION)));
    }

    @Test
    void openHighPriorityListMatchesTheSummaryIndicator() throws Exception {
        create("T56 alta abierta", IncidentStatus.REGISTERED, null, Priority.HIGH);
        create("T56 alta en progreso", IncidentStatus.IN_PROGRESS, technicianA, Priority.HIGH);
        createResolved("T56 alta resuelta", true, Priority.HIGH);
        create(
                "T56 alta cerrada",
                IncidentStatus.CLOSED_WITHOUT_SOLUTION,
                technicianA,
                Priority.HIGH);
        create("T56 baja abierta", IncidentStatus.REGISTERED, null, Priority.LOW);

        long highPriorityOpen =
                countInDatabase(
                        i ->
                                i.getPriority() == Priority.HIGH
                                        && i.getStatus() != IncidentStatus.RESOLVED
                                        && i.getStatus()
                                                != IncidentStatus.CLOSED_WITHOUT_SOLUTION);

        listAs(supervisor, "open", "true", "priority", "HIGH")
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath(
                                "$.incidents[*].title",
                                hasItems("T56 alta abierta", "T56 alta en progreso")))
                .andExpect(jsonPath("$.incidents[*].title", not(hasItem("T56 alta resuelta"))))
                .andExpect(jsonPath("$.incidents[*].title", not(hasItem("T56 alta cerrada"))))
                .andExpect(jsonPath("$.incidents[*].title", not(hasItem("T56 baja abierta"))))
                .andExpect(jsonPath("$.totalElements").value(highPriorityOpen));

        mockMvc.perform(get("/api/incidents/summary").header(USER_HEADER, supervisor.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actionCounts.highPriorityOpen").value(highPriorityOpen));
    }

    @Test
    void technicianOpenFilterStaysWithinItsOwnIncidents() throws Exception {
        create("T56 mío abierto", IncidentStatus.ASSIGNED, technicianA, Priority.LOW);
        createResolved("T56 mío resuelto", true, Priority.LOW);
        create("T56 ajeno abierto", IncidentStatus.ASSIGNED, technicianB, Priority.LOW);

        listAs(technicianA, "open", "true")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incidents[*].title", contains("T56 mío abierto")));
    }

    @Test
    void falseFlagsAndBlankSearchDoNotFilter() throws Exception {
        create("T47 asignado", IncidentStatus.ASSIGNED, technicianA, Priority.LOW);
        createResolved("T47 indexado", true, Priority.LOW);

        listAs(technicianA, "unassigned", "false", "pendingReview", "false", "open", "false", "q", "   ")
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath(
                                "$.incidents[*].title",
                                containsInAnyOrder("T47 asignado", "T47 indexado")));
    }

    @Test
    void searchesByTitleIgnoringCaseAndSurroundingSpaces() throws Exception {
        create("T47 Impresora ATASCADA zqx", IncidentStatus.REGISTERED, null, null);
        create("T47 Monitor apagado zqx", IncidentStatus.REGISTERED, null, null);

        listAs(supervisor, "q", "  impresora atascada ZQX ")
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.incidents[*].title", contains("T47 Impresora ATASCADA zqx")))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void searchesByVisibleCodeIgnoringCase() throws Exception {
        Incident wanted = create("T47 buscado", IncidentStatus.REGISTERED, null, null);
        create("T47 otro", IncidentStatus.REGISTERED, null, null);

        listAs(supervisor, "q", codeOf(wanted.getId()).toLowerCase())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incidents[*].title", contains("T47 buscado")))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void codeKeepsEveryDigitOfLongIdentifiers() throws Exception {
        // Se fija un id de más de cuatro cifras, que la secuencia aún no alcanza.
        long id = 987654L;
        jdbcTemplate.update(
                "INSERT INTO incidents (id, title, description, status, classification_status,"
                        + " created_by, created_at) VALUES (?, 'T47 id largo', 'Descripción',"
                        + " 'REGISTERED', 'PENDING', ?, ?)",
                id,
                supervisor.getId(),
                java.sql.Timestamp.from(CREATED_AT));

        listAs(supervisor, "q", codeOf(id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incidents[*].title", contains("T47 id largo")));
    }

    @ParameterizedTest
    @CsvSource({
        "100%, T47 cpu al 100% lit, T47 cpu al 1000 lit",
        "srv_db, T47 srv_db lit, T47 srvXdb lit",
        "c:\\temp, T47 c:\\temp lit, T47 c:temp lit",
    })
    void searchTreatsWildcardsAsPlainText(String query, String match, String other)
            throws Exception {
        create(match, IncidentStatus.ASSIGNED, technicianA, Priority.LOW);
        create(other, IncidentStatus.ASSIGNED, technicianA, Priority.LOW);

        listAs(technicianA, "q", query)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incidents[*].title", contains(match)));
    }

    @Test
    void combinesEveryFilter() throws Exception {
        createResolved("T47 combo wvk bueno", false, Priority.HIGH);
        createResolved("T47 combo wvk indexado", true, Priority.HIGH);
        createResolved("T47 combo wvk baja", false, Priority.LOW);
        createResolved("T47 otro texto", false, Priority.HIGH);
        create("T47 combo wvk activo", IncidentStatus.IN_PROGRESS, technicianA, Priority.HIGH);

        listAs(
                        supervisor,
                        "status", "RESOLVED",
                        "pendingReview", "true",
                        "priority", "HIGH",
                        "q", "combo wvk")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incidents[*].title", contains("T47 combo wvk bueno")))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void incompatibleFiltersGiveAnEmptyList() throws Exception {
        create("T47 pendiente", IncidentStatus.REGISTERED, null, null);

        listAs(supervisor, "classification", "PENDING", "priority", "HIGH")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incidents", hasSize(0)))
                .andExpect(jsonPath("$.empty").value(true))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void filtersAreAppliedBeforePaginating() throws Exception {
        for (int i = 1; i <= 3; i++) {
            create("T47 progreso " + i, IncidentStatus.IN_PROGRESS, technicianA, Priority.LOW);
            create("T47 asignado " + i, IncidentStatus.ASSIGNED, technicianA, Priority.LOW);
        }

        mockMvc.perform(
                        get("/api/incidents")
                                .header(USER_HEADER, technicianA.getId())
                                .param("status", "IN_PROGRESS")
                                .param("size", "2")
                                .param("page", "1"))
                .andExpect(status().isOk())
                // Misma fecha: desempata el id, así que en la segunda página queda el más antiguo.
                .andExpect(jsonPath("$.incidents[*].title", contains("T47 progreso 1")))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2));
    }

    @Test
    void technicianOnlyFiltersWithinItsOwnIncidents() throws Exception {
        create("T47 hjm de A", IncidentStatus.IN_PROGRESS, technicianA, Priority.LOW);
        Incident ofB =
                create("T47 hjm de B", IncidentStatus.IN_PROGRESS, technicianB, Priority.LOW);
        create("T47 hjm libre", IncidentStatus.REGISTERED, null, Priority.LOW);

        listAs(technicianA, "status", "IN_PROGRESS", "q", "hjm")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incidents[*].title", contains("T47 hjm de A")))
                .andExpect(jsonPath("$.totalElements").value(1));
        listAs(technicianA, "q", codeOf(ofB.getId()))
                .andExpect(jsonPath("$.incidents", hasSize(0)));
        listAs(technicianA, "unassigned", "true")
                .andExpect(jsonPath("$.incidents", hasSize(0)));
    }

    @ParameterizedTest
    @CsvSource({
        "status, OPEN",
        "classification, AI_CLASSIFIED",
        "unassigned, quizas",
        "pendingReview, 2",
        "open, quizas",
    })
    void invalidFilterValueIsRejectedWith422(String name, String value) throws Exception {
        listAs(supervisor, name, value)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("INVALID_PARAMETER"))
                .andExpect(jsonPath("$.message").value(containsString(name)));
    }
}
