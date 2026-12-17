package com.corporativoTI.SistemaInteligenteTI.incidents.controller;

import static org.hamcrest.Matchers.contains;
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
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/**
 * RF-8 (T-58): en la vista Activos el técnico recibe sus incidentes por prioridad (Alta, Media,
 * Baja) y, a igual prioridad, del más antiguo al más reciente, también entre páginas. El supervisor
 * y las demás vistas siguen del más reciente al más antiguo.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class IncidentTechnicianOrderTest {

    private static final String USER_HEADER = "X-User-Id";

    /** Marca común de los títulos: buscarla aísla la prueba de los datos que ya tenga la base. */
    private static final String MARK = "T58 rkx";

    private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.SECONDS);

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private IncidentRepository incidentRepository;

    private User supervisor;
    private User technician;

    @BeforeEach
    void setUp() {
        supervisor = userRepository.findByUsername("laura.supervisora").orElseThrow();
        technician = new User();
        technician.setUsername("tecnico.t58");
        technician.setFullName("Técnico T58");
        technician.setRole(Role.TECHNICIAN);
        technician.setArea(Area.APPLICATIONS);
        technician = userRepository.save(technician);
    }

    /** Crea un incidente del técnico creado hace {@code daysAgo} días; sin prioridad queda pendiente. */
    private void create(String name, IncidentStatus status, Priority priority, long daysAgo) {
        Instant createdAt = NOW.minus(daysAgo, ChronoUnit.DAYS);
        Incident incident = new Incident();
        incident.setTitle(MARK + " " + name);
        incident.setDescription("Descripción de la prueba");
        incident.setStatus(status);
        incident.setCreatedBy(supervisor);
        incident.setAssignedTo(technician);
        incident.setCreatedAt(createdAt);
        if (priority == null) {
            incident.setClassificationStatus(ClassificationStatus.PENDING);
        } else {
            incident.setClassificationStatus(ClassificationStatus.AI_CLASSIFIED);
            incident.setType(IncidentType.BUG);
            incident.setPriority(priority);
            incident.setArea(Area.APPLICATIONS);
        }
        if (status == IncidentStatus.RESOLVED) {
            incident.setSolution("Se reinició el servicio y se comprobó que responde.");
            incident.setClosedAt(createdAt);
        }
        if (status == IncidentStatus.CLOSED_WITHOUT_SOLUTION) {
            incident.setClosureReason(ClosureReason.DUPLICATE);
            incident.setClosedAt(createdAt);
        }
        incidentRepository.save(incident);
    }

    /** Cinco activos creados en desorden: la prioridad y la antigüedad deciden el orden. */
    private void createActiveIncidents() {
        create("baja nueva", IncidentStatus.ASSIGNED, Priority.LOW, 1);
        create("alta nueva", IncidentStatus.IN_PROGRESS, Priority.HIGH, 2);
        create("media", IncidentStatus.ASSIGNED, Priority.MEDIUM, 3);
        create("baja antigua", IncidentStatus.ASSIGNED, Priority.LOW, 30);
        create("alta antigua", IncidentStatus.ASSIGNED, Priority.HIGH, 20);
    }

    private static String[] titles(String... names) {
        String[] titles = new String[names.length];
        for (int i = 0; i < names.length; i++) {
            titles[i] = MARK + " " + names[i];
        }
        return titles;
    }

    private ResultActions listAs(User actor, String... params) throws Exception {
        var request = get("/api/incidents").header(USER_HEADER, actor.getId()).param("q", MARK);
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        return mockMvc.perform(request);
    }

    @Test
    void technicianActiveViewOrdersByPriorityThenOldestFirst() throws Exception {
        createActiveIncidents();

        listAs(technician, "view", "ACTIVE")
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath(
                                "$.incidents[*].title",
                                contains(
                                        titles(
                                                "alta antigua",
                                                "alta nueva",
                                                "media",
                                                "baja antigua",
                                                "baja nueva"))))
                .andExpect(jsonPath("$.totalElements").value(5));
    }

    @Test
    void incidentsWithoutPriorityGoLast() throws Exception {
        create("baja", IncidentStatus.ASSIGNED, Priority.LOW, 1);
        create("sin prioridad", IncidentStatus.ASSIGNED, null, 0);
        create("alta", IncidentStatus.ASSIGNED, Priority.HIGH, 1);

        listAs(technician, "view", "ACTIVE")
                .andExpect(
                        jsonPath(
                                "$.incidents[*].title",
                                contains(titles("alta", "baja", "sin prioridad"))));
    }

    @Test
    void sameDateKeepsAStableOrderByIdentifier() throws Exception {
        create("empate 1", IncidentStatus.ASSIGNED, Priority.HIGH, 5);
        create("empate 2", IncidentStatus.ASSIGNED, Priority.HIGH, 5);
        create("empate 3", IncidentStatus.ASSIGNED, Priority.HIGH, 5);

        listAs(technician, "view", "ACTIVE")
                .andExpect(
                        jsonPath(
                                "$.incidents[*].title",
                                contains(titles("empate 1", "empate 2", "empate 3"))));
    }

    @Test
    void theOrderHoldsAcrossPages() throws Exception {
        createActiveIncidents();
        List<String> expected =
                List.of(
                        titles(
                                "alta antigua",
                                "alta nueva",
                                "media",
                                "baja antigua",
                                "baja nueva"));
        List<String> seen = new ArrayList<>();

        for (int page = 0; page < 3; page++) {
            String body =
                    listAs(technician, "view", "ACTIVE", "size", "2", "page", String.valueOf(page))
                            .andExpect(status().isOk())
                            .andExpect(jsonPath("$.totalElements").value(5))
                            .andExpect(jsonPath("$.totalPages").value(3))
                            .andReturn()
                            .getResponse()
                            .getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
            com.jayway.jsonpath.JsonPath.<List<String>>read(body, "$.incidents[*].title")
                    .forEach(seen::add);
        }

        org.junit.jupiter.api.Assertions.assertEquals(expected, seen);
    }

    @Test
    void priorityFilterKeepsTheOldestFirstOrder() throws Exception {
        createActiveIncidents();

        listAs(technician, "view", "ACTIVE", "priority", "LOW")
                .andExpect(
                        jsonPath(
                                "$.incidents[*].title",
                                contains(titles("baja antigua", "baja nueva"))));
    }

    @Test
    void technicianFinishedAllAndDefaultViewsKeepNewestFirst() throws Exception {
        create("resuelto nuevo", IncidentStatus.RESOLVED, Priority.LOW, 1);
        create("cerrado antiguo", IncidentStatus.CLOSED_WITHOUT_SOLUTION, Priority.HIGH, 40);
        create("resuelto medio", IncidentStatus.RESOLVED, Priority.MEDIUM, 10);

        listAs(technician, "view", "FINISHED")
                .andExpect(
                        jsonPath(
                                "$.incidents[*].title",
                                contains(
                                        titles(
                                                "resuelto nuevo",
                                                "resuelto medio",
                                                "cerrado antiguo"))));
        listAs(technician, "view", "ALL")
                .andExpect(
                        jsonPath(
                                "$.incidents[*].title",
                                contains(
                                        titles(
                                                "resuelto nuevo",
                                                "resuelto medio",
                                                "cerrado antiguo"))));
        listAs(technician)
                .andExpect(
                        jsonPath(
                                "$.incidents[*].title",
                                contains(
                                        titles(
                                                "resuelto nuevo",
                                                "resuelto medio",
                                                "cerrado antiguo"))));
    }

    @Test
    void technicianOpenFilterWithoutViewKeepsNewestFirst() throws Exception {
        createActiveIncidents();

        listAs(technician, "open", "true")
                .andExpect(
                        jsonPath(
                                "$.incidents[*].title",
                                contains(
                                        titles(
                                                "baja nueva",
                                                "alta nueva",
                                                "media",
                                                "alta antigua",
                                                "baja antigua"))));
    }

    @Test
    void supervisorActiveViewKeepsNewestFirst() throws Exception {
        createActiveIncidents();

        listAs(supervisor, "view", "ACTIVE")
                .andExpect(
                        jsonPath(
                                "$.incidents[*].title",
                                contains(
                                        titles(
                                                "baja nueva",
                                                "alta nueva",
                                                "media",
                                                "alta antigua",
                                                "baja antigua"))));
    }
}
