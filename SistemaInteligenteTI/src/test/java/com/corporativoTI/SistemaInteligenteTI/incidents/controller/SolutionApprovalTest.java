package com.corporativoTI.SistemaInteligenteTI.incidents.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.corporativoTI.SistemaInteligenteTI.ai.client.AiClient;
import com.corporativoTI.SistemaInteligenteTI.ai.dto.EmbeddingRequest;
import com.corporativoTI.SistemaInteligenteTI.ai.dto.EmbeddingResponse;
import com.corporativoTI.SistemaInteligenteTI.ai.model.AiResult;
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
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/**
 * RF-13 (T-68, sustituye a T-33): {@code POST /api/incidents/{id}/solution/approval} indexa la
 * solución y la pasa a {@code INDEXED}; si la IA falla sigue {@code PENDING_REVIEW} y se puede
 * aprobar de nuevo. Solo el supervisor; una solución ya decidida o un incidente no Resuelto dan
 * 409. El cliente de IA está simulado (RNF-9).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SolutionApprovalTest {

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
        technician.setUsername("tecnico.t68");
        technician.setFullName("Técnico T68");
        technician.setRole(Role.TECHNICIAN);
        technician.setArea(Area.APPLICATIONS);
        technician = userRepository.save(technician);
    }

    private Incident resolved(KnowledgeStatus knowledgeStatus) {
        Incident incident = baseIncident(IncidentStatus.RESOLVED);
        incident.setSolution(SOLUTION);
        incident.setClosedAt(Instant.now());
        incident.setKnowledgeStatus(knowledgeStatus);
        incident.setIndexed(knowledgeStatus == KnowledgeStatus.INDEXED);
        incident.setKnowledgeStatus(knowledgeStatus);
        return incidentRepository.saveAndFlush(incident);
    }

    private Incident baseIncident(IncidentStatus status) {
        Incident incident = new Incident();
        incident.setTitle("T68 incidente");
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

    private ResultActions approve(User actor, Long id) throws Exception {
        return mockMvc.perform(
                post("/api/incidents/{id}/solution/approval", id).header(USER_HEADER, actor.getId()));
    }

    private List<IncidentEventAction> actionsOf(Incident incident) {
        return eventRepository.findByIncidentIdOrderByIdAsc(incident.getId()).stream()
                .map(IncidentEvent::getAction)
                .toList();
    }

    private void aiIndexesCorrectly() {
        when(aiClient.index(any()))
                .thenReturn(new AiResult.Success<>(new EmbeddingResponse(true, "modelo-simulado", 384)));
    }

    @Test
    void approvingIndexesTheSolutionAndMarksItIndexed() throws Exception {
        Incident incident = resolved(KnowledgeStatus.PENDING_REVIEW);
        aiIndexesCorrectly();

        approve(supervisor, incident.getId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"))
                .andExpect(jsonPath("$.knowledgeStatus").value("INDEXED"))
                .andExpect(jsonPath("$.indexed").value(true));

        ArgumentCaptor<EmbeddingRequest> captor = ArgumentCaptor.forClass(EmbeddingRequest.class);
        verify(aiClient).index(captor.capture());
        assertThat(captor.getValue().incidentId()).isEqualTo(incident.getId());
        assertThat(captor.getValue().solution()).isEqualTo(SOLUTION);

        Incident saved = incidentRepository.findById(incident.getId()).orElseThrow();
        assertThat(saved.getKnowledgeStatus()).isEqualTo(KnowledgeStatus.INDEXED);
        assertThat(saved.isIndexed()).isTrue();
    }

    @Test
    void approvalRecordsTheIndexedEventWithTheSupervisor() throws Exception {
        Incident incident = resolved(KnowledgeStatus.PENDING_REVIEW);
        aiIndexesCorrectly();

        approve(supervisor, incident.getId()).andExpect(status().isOk());

        List<IncidentEvent> events = eventRepository.findByIncidentIdOrderByIdAsc(incident.getId());
        assertThat(events).hasSize(1);
        assertThat(events.get(0).getAction()).isEqualTo(IncidentEventAction.INDEXED);
        assertThat(events.get(0).getPerformedBy().getId()).isEqualTo(supervisor.getId());
    }

    @Test
    void staysPendingReviewAndRecordsTheFailureWhenTheAiFails() throws Exception {
        Incident incident = resolved(KnowledgeStatus.PENDING_REVIEW);
        when(aiClient.index(any())).thenReturn(new AiResult.Unavailable<>("HttpTimeoutException"));

        approve(supervisor, incident.getId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"))
                .andExpect(jsonPath("$.solution").value(SOLUTION))
                .andExpect(jsonPath("$.knowledgeStatus").value("PENDING_REVIEW"))
                .andExpect(jsonPath("$.indexed").value(false));

        Incident saved = incidentRepository.findById(incident.getId()).orElseThrow();
        assertThat(saved.getKnowledgeStatus()).isEqualTo(KnowledgeStatus.PENDING_REVIEW);
        assertThat(saved.isIndexed()).isFalse();
        assertThat(actionsOf(saved)).containsExactly(IncidentEventAction.INDEXING_FAILED);
    }

    @Test
    void canApproveAgainAfterAFailure() throws Exception {
        Incident incident = resolved(KnowledgeStatus.PENDING_REVIEW);
        when(aiClient.index(any()))
                .thenReturn(new AiResult.Unavailable<>("HttpTimeoutException"))
                .thenReturn(new AiResult.Success<>(new EmbeddingResponse(true, "modelo-simulado", 384)));

        approve(supervisor, incident.getId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.knowledgeStatus").value("PENDING_REVIEW"));
        approve(supervisor, incident.getId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.knowledgeStatus").value("INDEXED"))
                .andExpect(jsonPath("$.indexed").value(true));

        verify(aiClient, times(2)).index(any());
        assertThat(actionsOf(incident))
                .containsExactly(IncidentEventAction.INDEXING_FAILED, IncidentEventAction.INDEXED);
    }

    @Test
    void technicianCannotApproveAndTheAiIsNotCalled() throws Exception {
        Incident incident = resolved(KnowledgeStatus.PENDING_REVIEW);

        approve(technician, incident.getId())
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN_ROLE"));

        verify(aiClient, never()).index(any());
        assertThat(incidentRepository.findById(incident.getId()).orElseThrow().getKnowledgeStatus())
                .isEqualTo(KnowledgeStatus.PENDING_REVIEW);
    }

    @Test
    void rejectsAnAlreadyIndexedSolutionWithoutCallingTheAi() throws Exception {
        Incident incident = resolved(KnowledgeStatus.INDEXED);

        approve(supervisor, incident.getId())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("SOLUTION_ALREADY_DECIDED"));

        verify(aiClient, never()).index(any());
    }

    @Test
    void rejectsAnAlreadyRejectedSolutionWithoutCallingTheAi() throws Exception {
        Incident incident = resolved(KnowledgeStatus.REJECTED);

        approve(supervisor, incident.getId())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("SOLUTION_ALREADY_DECIDED"));

        verify(aiClient, never()).index(any());
        assertThat(incidentRepository.findById(incident.getId()).orElseThrow().getKnowledgeStatus())
                .isEqualTo(KnowledgeStatus.REJECTED);
    }

    @Test
    void rejectsIncidentsThatAreNotResolvedWithoutCallingTheAi() throws Exception {
        Incident inProgress = incidentRepository.saveAndFlush(baseIncident(IncidentStatus.IN_PROGRESS));

        approve(supervisor, inProgress.getId())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("INCIDENT_NOT_RESOLVED"));

        verify(aiClient, never()).index(any());
    }

    @Test
    void unknownIncidentReturns404() throws Exception {
        approve(supervisor, 999_999_999L)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("INCIDENT_NOT_FOUND"));
    }

    @Test
    void requestWithoutActiveUserReturns400() throws Exception {
        mockMvc.perform(post("/api/incidents/1/solution/approval"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("MISSING_ACTIVE_USER"));
    }

    @Test
    void theOldIndexRetryEndpointNoLongerExists() throws Exception {
        Incident incident = resolved(KnowledgeStatus.PENDING_REVIEW);

        mockMvc.perform(
                        post("/api/incidents/{id}/index/retry", incident.getId())
                                .header(USER_HEADER, supervisor.getId()))
                .andExpect(status().is4xxClientError());

        verify(aiClient, never()).index(any());
    }
}
