package com.corporativoTI.SistemaInteligenteTI.incidents.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.corporativoTI.SistemaInteligenteTI.ai.client.AiClient;
import com.corporativoTI.SistemaInteligenteTI.audit.model.IncidentEvent;
import com.corporativoTI.SistemaInteligenteTI.audit.model.IncidentEventAction;
import com.corporativoTI.SistemaInteligenteTI.audit.repository.IncidentEventRepository;
import com.corporativoTI.SistemaInteligenteTI.catalog.model.Area;
import com.corporativoTI.SistemaInteligenteTI.catalog.model.IncidentType;
import com.corporativoTI.SistemaInteligenteTI.catalog.model.Priority;
import com.corporativoTI.SistemaInteligenteTI.incidents.model.ClassificationStatus;
import com.corporativoTI.SistemaInteligenteTI.incidents.model.Incident;
import com.corporativoTI.SistemaInteligenteTI.incidents.model.IncidentStatus;
import com.corporativoTI.SistemaInteligenteTI.incidents.model.KnowledgeStatus;
import com.corporativoTI.SistemaInteligenteTI.incidents.repository.IncidentRepository;
import com.corporativoTI.SistemaInteligenteTI.users.model.Role;
import com.corporativoTI.SistemaInteligenteTI.users.model.User;
import com.corporativoTI.SistemaInteligenteTI.users.repository.UserRepository;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/**
 * RF-13 (T-69): {@code POST /api/incidents/{id}/solution/rejection} pasa la solución a {@code
 * REJECTED} y registra {@code SOLUTION_REJECTED} con el supervisor; nunca se indexa (no se llama a
 * la IA). Un técnico recibe 403 y una solución ya decidida o un incidente no Resuelto, 409. El
 * cliente de IA está simulado (RNF-9).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SolutionRejectionTest {

    private static final String USER_HEADER = "X-User-Id";
    private static final String SOLUTION =
            "Se reinició el servicio y se verificó el funcionamiento correcto.";

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private IncidentRepository incidentRepository;
    @Autowired private IncidentEventRepository eventRepository;

    @MockitoBean private AiClient aiClient;

    private User supervisor;
    private User technician;

    @BeforeEach
    void setUp() {
        supervisor = userRepository.findByUsername("laura.supervisora").orElseThrow();
        technician = new User();
        technician.setUsername("tecnico.t69");
        technician.setFullName("Técnico T69");
        technician.setRole(Role.TECHNICIAN);
        technician.setArea(Area.APPLICATIONS);
        technician = userRepository.save(technician);
    }

    private Incident baseIncident(IncidentStatus status) {
        Incident incident = new Incident();
        incident.setTitle("T69 incidente");
        incident.setDescription("Descripción");
        incident.setStatus(status);
        incident.setClassificationStatus(ClassificationStatus.AI_CLASSIFIED);
        incident.setType(IncidentType.BUG);
        incident.setPriority(Priority.HIGH);
        incident.setArea(Area.APPLICATIONS);
        incident.setCreatedBy(supervisor);
        incident.setAssignedTo(technician);
        incident.setCreatedAt(Instant.now());
        return incident;
    }

    private Incident resolved(KnowledgeStatus knowledgeStatus) {
        Incident incident = baseIncident(IncidentStatus.RESOLVED);
        incident.setSolution(SOLUTION);
        incident.setClosedAt(Instant.now());
        incident.setIndexed(knowledgeStatus == KnowledgeStatus.INDEXED);
        incident.setKnowledgeStatus(knowledgeStatus);
        return incidentRepository.saveAndFlush(incident);
    }

    private ResultActions reject(User actor, Long id) throws Exception {
        return mockMvc.perform(
                post("/api/incidents/{id}/solution/rejection", id).header(USER_HEADER, actor.getId()));
    }

    @Test
    void rejectingMarksTheSolutionRejectedAndKeepsItOutOfTheHistory() throws Exception {
        Incident incident = resolved(KnowledgeStatus.PENDING_REVIEW);

        reject(supervisor, incident.getId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"))
                .andExpect(jsonPath("$.knowledgeStatus").value("REJECTED"))
                .andExpect(jsonPath("$.indexed").value(false))
                .andExpect(jsonPath("$.solution").value(SOLUTION));

        Incident saved = incidentRepository.findById(incident.getId()).orElseThrow();
        assertThat(saved.getKnowledgeStatus()).isEqualTo(KnowledgeStatus.REJECTED);
        assertThat(saved.isIndexed()).isFalse();
        verifyNoInteractions(aiClient);
    }

    @Test
    void recordsTheRejectionEventWithTheSupervisor() throws Exception {
        Incident incident = resolved(KnowledgeStatus.PENDING_REVIEW);

        reject(supervisor, incident.getId()).andExpect(status().isOk());

        List<IncidentEvent> events = eventRepository.findByIncidentIdOrderByIdAsc(incident.getId());
        assertThat(events).hasSize(1);
        assertThat(events.get(0).getAction()).isEqualTo(IncidentEventAction.SOLUTION_REJECTED);
        assertThat(events.get(0).getPerformedBy().getId()).isEqualTo(supervisor.getId());
    }

    @Test
    void technicianCannotReject() throws Exception {
        Incident incident = resolved(KnowledgeStatus.PENDING_REVIEW);

        reject(technician, incident.getId())
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN_ROLE"));

        assertThat(incidentRepository.findById(incident.getId()).orElseThrow().getKnowledgeStatus())
                .isEqualTo(KnowledgeStatus.PENDING_REVIEW);
        assertThat(eventRepository.findByIncidentIdOrderByIdAsc(incident.getId())).isEmpty();
    }

    @Test
    void rejectsAnAlreadyRejectedSolution() throws Exception {
        Incident incident = resolved(KnowledgeStatus.REJECTED);

        reject(supervisor, incident.getId())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("SOLUTION_ALREADY_DECIDED"));
    }

    @Test
    void cannotRejectAnAlreadyIndexedSolution() throws Exception {
        Incident incident = resolved(KnowledgeStatus.INDEXED);

        reject(supervisor, incident.getId())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("SOLUTION_ALREADY_DECIDED"));

        Incident saved = incidentRepository.findById(incident.getId()).orElseThrow();
        assertThat(saved.getKnowledgeStatus()).isEqualTo(KnowledgeStatus.INDEXED);
        assertThat(saved.isIndexed()).isTrue();
    }

    @Test
    void rejectsIncidentsThatAreNotResolved() throws Exception {
        Incident inProgress = incidentRepository.saveAndFlush(baseIncident(IncidentStatus.IN_PROGRESS));

        reject(supervisor, inProgress.getId())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("INCIDENT_NOT_RESOLVED"));
    }

    @Test
    void aRejectedSolutionCannotBeApprovedLater() throws Exception {
        Incident incident = resolved(KnowledgeStatus.PENDING_REVIEW);
        reject(supervisor, incident.getId()).andExpect(status().isOk());

        mockMvc.perform(
                        post("/api/incidents/{id}/solution/approval", incident.getId())
                                .header(USER_HEADER, supervisor.getId()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("SOLUTION_ALREADY_DECIDED"));

        verifyNoInteractions(aiClient);
    }

    @Test
    void unknownIncidentReturns404() throws Exception {
        reject(supervisor, 999_999_999L)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("INCIDENT_NOT_FOUND"));
    }

    @Test
    void requestWithoutActiveUserReturns400() throws Exception {
        mockMvc.perform(post("/api/incidents/1/solution/rejection"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("MISSING_ACTIVE_USER"));
    }
}
