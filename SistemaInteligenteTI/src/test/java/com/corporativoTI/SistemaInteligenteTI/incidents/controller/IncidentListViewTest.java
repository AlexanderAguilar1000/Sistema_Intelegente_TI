package com.corporativoTI.SistemaInteligenteTI.incidents.controller;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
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
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/**
 * RF-8 (T-57): {@code GET /api/incidents?view=} reparte el listado en activos y finalizados. La vista
 * se combina con los demás filtros, antes de paginar y dentro de lo que el usuario puede ver.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class IncidentListViewTest {

    private static final String USER_HEADER = "X-User-Id";

    /** Marca común de los títulos: buscarla aísla la prueba de los datos que ya tenga la base. */
    private static final String MARK = "T57 qvz";

    private static final Instant CREATED_AT = Instant.now().truncatedTo(ChronoUnit.SECONDS);

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private IncidentRepository incidentRepository;

    private User supervisor;
    private User technicianA;
    private User technicianB;

    @BeforeEach
    void setUp() {
        supervisor = userRepository.findByUsername("laura.supervisora").orElseThrow();
        technicianA = createTechnician("tecnico.t57.a");
        technicianB = createTechnician("tecnico.t57.b");
    }

    private User createTechnician(String username) {
        User technician = new User();
        technician.setUsername(username);
        technician.setFullName("Técnico " + username);
        technician.setRole(Role.TECHNICIAN);
        technician.setArea(Area.APPLICATIONS);
        return userRepository.save(technician);
    }

    private void create(String name, IncidentStatus status, User assignedTo, Priority priority) {
        Incident incident = new Incident();
        incident.setTitle(MARK + " " + name);
        incident.setDescription("Descripción de la prueba");
        incident.setStatus(status);
        incident.setCreatedBy(supervisor);
        incident.setAssignedTo(assignedTo);
        incident.setCreatedAt(CREATED_AT);
        incident.setClassificationStatus(ClassificationStatus.AI_CLASSIFIED);
        incident.setType(IncidentType.BUG);
        incident.setPriority(priority);
        incident.setArea(Area.APPLICATIONS);
        if (status == IncidentStatus.RESOLVED) {
            incident.setSolution("Se reinició el servicio y se comprobó que responde.");
            incident.setClosedAt(CREATED_AT);
        }
        if (status == IncidentStatus.CLOSED_WITHOUT_SOLUTION) {
            incident.setClosureReason(ClosureReason.DUPLICATE);
            incident.setClosedAt(CREATED_AT);
        }
        incidentRepository.save(incident);
    }

    /** Un incidente del técnico A en cada estado; Registrado no tiene técnico. */
    private void createOneOfEachStatus() {
        create("registrado", IncidentStatus.REGISTERED, null, Priority.LOW);
        create("asignado", IncidentStatus.ASSIGNED, technicianA, Priority.HIGH);
        create("progreso", IncidentStatus.IN_PROGRESS, technicianA, Priority.LOW);
        create("resuelto", IncidentStatus.RESOLVED, technicianA, Priority.HIGH);
        create("cerrado", IncidentStatus.CLOSED_WITHOUT_SOLUTION, technicianA, Priority.LOW);
    }

    private static String[] titles(String... names) {
        String[] titles = new String[names.length];
        for (int i = 0; i < names.length; i++) {
            titles[i] = MARK + " " + names[i];
        }
        return titles;
    }

    /** Busca los incidentes de la prueba como {@code actor}; los parámetros van en pares. */
    private ResultActions listAs(User actor, String... params) throws Exception {
        var request = get("/api/incidents").header(USER_HEADER, actor.getId()).param("q", MARK);
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        return mockMvc.perform(request);
    }

    @Test
    void activeViewKeepsRegisteredAssignedAndInProgress() throws Exception {
        createOneOfEachStatus();

        listAs(supervisor, "view", "ACTIVE")
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath(
                                "$.incidents[*].title",
                                containsInAnyOrder(titles("registrado", "asignado", "progreso"))))
                .andExpect(jsonPath("$.totalElements").value(3));
    }

    @Test
    void finishedViewKeepsResolvedAndClosedWithoutSolution() throws Exception {
        createOneOfEachStatus();

        listAs(supervisor, "view", "FINISHED")
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath(
                                "$.incidents[*].title",
                                containsInAnyOrder(titles("resuelto", "cerrado"))))
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    void allViewAndMissingViewDoNotFilter() throws Exception {
        createOneOfEachStatus();

        listAs(supervisor, "view", "ALL").andExpect(jsonPath("$.totalElements").value(5));
        listAs(supervisor).andExpect(jsonPath("$.totalElements").value(5));
    }

    @Test
    void viewCombinesWithOtherFiltersBeforePaginating() throws Exception {
        createOneOfEachStatus();

        listAs(supervisor, "view", "ACTIVE", "priority", "LOW", "size", "1", "page", "1")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incidents", hasSize(1)))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2));
        listAs(supervisor, "view", "FINISHED", "status", "RESOLVED")
                .andExpect(jsonPath("$.incidents[*].title", contains(titles("resuelto"))));
    }

    @Test
    void contradictoryViewAndStatusGiveAnEmptyList() throws Exception {
        createOneOfEachStatus();

        listAs(supervisor, "view", "ACTIVE", "status", "RESOLVED")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incidents", hasSize(0)))
                .andExpect(jsonPath("$.empty").value(true))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void technicianViewStaysWithinItsOwnIncidents() throws Exception {
        create("mío activo", IncidentStatus.ASSIGNED, technicianA, Priority.LOW);
        create("mío resuelto", IncidentStatus.RESOLVED, technicianA, Priority.LOW);
        create("ajeno activo", IncidentStatus.ASSIGNED, technicianB, Priority.LOW);
        create("ajeno resuelto", IncidentStatus.RESOLVED, technicianB, Priority.LOW);

        listAs(technicianA, "view", "ACTIVE")
                .andExpect(jsonPath("$.incidents[*].title", contains(titles("mío activo"))));
        listAs(technicianA, "view", "FINISHED")
                .andExpect(jsonPath("$.incidents[*].title", contains(titles("mío resuelto"))));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ARCHIVED", "1"})
    void invalidViewIsRejectedWith422(String view) throws Exception {
        listAs(supervisor, "view", view)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("INVALID_PARAMETER"))
                .andExpect(jsonPath("$.message").value(containsString("view")));
    }
}
