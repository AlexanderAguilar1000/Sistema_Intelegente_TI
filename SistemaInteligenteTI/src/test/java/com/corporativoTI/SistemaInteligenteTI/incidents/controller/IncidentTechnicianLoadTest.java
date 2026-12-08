package com.corporativoTI.SistemaInteligenteTI.incidents.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * RF-16 (T-51): el resumen del Panel incluye la carga por técnico: todos los técnicos con su área y
 * su número de incidentes Asignados o En progreso, incluidos los que tienen cero.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class IncidentTechnicianLoadTest {

    private static final String USER_HEADER = "X-User-Id";

    private static final String SOLUTION = "Se reinició el servicio y se comprobó que responde.";

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private IncidentRepository incidentRepository;

    private User supervisor;
    private User busy;
    private User idle;

    @BeforeEach
    void setUp() {
        supervisor = userRepository.findByUsername("laura.supervisora").orElseThrow();
        busy = createTechnician("tecnico.t51.ocupado", "Técnico T51 Ocupado", Area.APPLICATIONS);
        idle = createTechnician("tecnico.t51.libre", "Técnico T51 Libre", Area.DATABASE);
    }

    private User createTechnician(String username, String fullName, Area area) {
        User technician = new User();
        technician.setUsername(username);
        technician.setFullName(fullName);
        technician.setRole(Role.TECHNICIAN);
        technician.setArea(area);
        return userRepository.save(technician);
    }

    /** Incidente clasificado, asignado y coherente con las restricciones de la base. */
    private Incident newIncident(IncidentStatus status, User assignee) {
        Incident incident = new Incident();
        incident.setTitle("T51 incidente");
        incident.setDescription("Descripción de la prueba");
        incident.setStatus(status);
        incident.setCreatedBy(supervisor);
        incident.setCreatedAt(Instant.now());
        incident.setClassificationStatus(ClassificationStatus.AI_CLASSIFIED);
        incident.setType(IncidentType.BUG);
        incident.setPriority(Priority.MEDIUM);
        incident.setArea(assignee.getArea());
        incident.setAssignedTo(assignee);
        incident.setAssignedAt(Instant.now());
        return incident;
    }

    private void createActive(IncidentStatus status, User assignee) {
        incidentRepository.save(newIncident(status, assignee));
    }

    private void createResolved(User assignee) {
        Incident incident = newIncident(IncidentStatus.RESOLVED, assignee);
        incident.setSolution(SOLUTION);
        incident.setClosedAt(Instant.now());
        incidentRepository.save(incident);
    }

    private void createClosedWithoutSolution(User assignee) {
        Incident incident = newIncident(IncidentStatus.CLOSED_WITHOUT_SOLUTION, assignee);
        incident.setClosureReason(ClosureReason.DUPLICATE);
        incident.setClosedAt(Instant.now());
        incidentRepository.save(incident);
    }

    private List<Map<String, Object>> technicianLoad() throws Exception {
        String body =
                mockMvc.perform(
                                get("/api/incidents/summary")
                                        .header(USER_HEADER, supervisor.getId()))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString(StandardCharsets.UTF_8);
        return JsonPath.read(body, "$.technicianLoad");
    }

    private static long idOf(Map<String, Object> row) {
        return ((Number) row.get("technicianId")).longValue();
    }

    private Map<String, Object> rowOf(User technician) throws Exception {
        return technicianLoad().stream()
                .filter(row -> idOf(row) == technician.getId())
                .findFirst()
                .orElseThrow();
    }

    private int activeIncidentsOf(User technician) throws Exception {
        return (Integer) rowOf(technician).get("activeIncidents");
    }

    @Test
    void eachRowCarriesTheTechnicianWithAreaAndLoad() throws Exception {
        createActive(IncidentStatus.ASSIGNED, busy);

        Map<String, Object> row = rowOf(busy);

        assertEquals(Set.of("technicianId", "fullName", "area", "activeIncidents"), row.keySet());
        assertEquals("Técnico T51 Ocupado", row.get("fullName"));
        assertEquals("APPLICATIONS", row.get("area"));
        assertEquals(1, row.get("activeIncidents"));
    }

    @Test
    void countsAssignedAndInProgressOfEachTechnician() throws Exception {
        createActive(IncidentStatus.ASSIGNED, busy);
        createActive(IncidentStatus.ASSIGNED, busy);
        createActive(IncidentStatus.IN_PROGRESS, busy);
        createActive(IncidentStatus.IN_PROGRESS, idle);

        assertEquals(3, activeIncidentsOf(busy));
        assertEquals(1, activeIncidentsOf(idle));
    }

    @Test
    void resolvedAndClosedIncidentsDoNotCount() throws Exception {
        createActive(IncidentStatus.IN_PROGRESS, busy);
        createResolved(busy);
        createClosedWithoutSolution(busy);
        createResolved(idle);
        createClosedWithoutSolution(idle);

        assertEquals(1, activeIncidentsOf(busy));
        assertEquals(0, activeIncidentsOf(idle));
    }

    @Test
    void listsEveryTechnicianOnceEvenWithoutIncidentsAndNoSupervisor() throws Exception {
        createActive(IncidentStatus.ASSIGNED, busy);
        createActive(IncidentStatus.ASSIGNED, busy);

        List<Long> expected =
                userRepository.findByRoleOrderByFullName(Role.TECHNICIAN).stream()
                        .map(User::getId)
                        .sorted()
                        .toList();
        List<Long> actual =
                technicianLoad().stream().map(IncidentTechnicianLoadTest::idOf).sorted().toList();

        assertEquals(expected, actual);
        assertEquals(0, activeIncidentsOf(idle));
    }

    @Test
    void techniciansComeOrderedByName() throws Exception {
        List<String> names =
                technicianLoad().stream().map(row -> (String) row.get("fullName")).toList();

        List<String> expected =
                userRepository.findByRoleOrderByFullName(Role.TECHNICIAN).stream()
                        .map(User::getFullName)
                        .toList();

        assertEquals(expected, names);
    }
}
