package com.corporativoTI.SistemaInteligenteTI.incidents.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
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
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/**
 * RF-12, RF-13 (T-67, reescribe T-32): al resolver, la solución queda {@code PENDING_REVIEW} y el
 * backend no llama al servicio de IA; el incidente se resuelve igual con la IA caída (RNF-8). La
 * indexación ocurre solo cuando el supervisor aprueba (T-68). El cliente de IA está simulado
 * (RNF-9).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class IncidentResolutionIndexingTest {

    private static final String USER_HEADER = "X-User-Id";
    private static final String SOLUTION =
            "Se reinició el servicio y se verificó el funcionamiento correcto.";

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private IncidentRepository incidentRepository;
    @Autowired private IncidentEventRepository eventRepository;

    @MockitoBean private AiClient aiClient;

    private User technician;
    private Incident incident;

    @BeforeEach
    void setUp() {
        User supervisor = userRepository.findByUsername("laura.supervisora").orElseThrow();
        technician = new User();
        technician.setUsername("tecnico.t32");
        technician.setFullName("Técnico T32");
        technician.setRole(Role.TECHNICIAN);
        technician.setArea(Area.APPLICATIONS);
        technician = userRepository.save(technician);

        incident = new Incident();
        incident.setTitle("T32 en progreso");
        incident.setDescription("Descripción");
        incident.setStatus(IncidentStatus.IN_PROGRESS);
        incident.setClassificationStatus(ClassificationStatus.AI_CLASSIFIED);
        incident.setType(IncidentType.BUG);
        incident.setPriority(Priority.HIGH);
        incident.setArea(Area.APPLICATIONS);
        incident.setCreatedBy(supervisor);
        incident.setAssignedTo(technician);
        incident.setCreatedAt(Instant.now());
        incident = incidentRepository.saveAndFlush(incident);
    }

    private ResultActions resolve() throws Exception {
        return mockMvc.perform(
                post("/api/incidents/{id}/resolution", incident.getId())
                        .header(USER_HEADER, technician.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"solution\": \"" + SOLUTION + "\"}"));
    }

    private List<IncidentEventAction> actions() {
        return eventRepository.findByIncidentIdOrderByIdAsc(incident.getId()).stream()
                .map(IncidentEvent::getAction)
                .toList();
    }

    @Test
    void leavesTheSolutionPendingReviewAndDoesNotCallTheAi() throws Exception {
        resolve()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"))
                .andExpect(jsonPath("$.knowledgeStatus").value("PENDING_REVIEW"))
                .andExpect(jsonPath("$.indexed").value(false));

        Incident saved = incidentRepository.findById(incident.getId()).orElseThrow();
        assertThat(saved.getStatus()).isEqualTo(IncidentStatus.RESOLVED);
        assertThat(saved.getKnowledgeStatus()).isEqualTo(KnowledgeStatus.PENDING_REVIEW);
        assertThat(saved.isIndexed()).isFalse();
        assertThat(saved.getSolution()).isEqualTo(SOLUTION);
        verifyNoInteractions(aiClient);
    }

    @Test
    void recordsOnlyTheResolvedEvent() throws Exception {
        resolve().andExpect(status().isOk());

        assertThat(actions()).containsExactly(IncidentEventAction.RESOLVED);
    }

    @Test
    void resolvesNormallyEvenWhenTheAiIsDown() throws Exception {
        when(aiClient.index(any())).thenThrow(new IllegalStateException("IA caída"));

        resolve().andExpect(status().isOk()).andExpect(jsonPath("$.status").value("RESOLVED"));

        Incident saved = incidentRepository.findById(incident.getId()).orElseThrow();
        assertThat(saved.getStatus()).isEqualTo(IncidentStatus.RESOLVED);
        assertThat(saved.getClosedAt()).isNotNull();
        assertThat(saved.getKnowledgeStatus()).isEqualTo(KnowledgeStatus.PENDING_REVIEW);
        assertThat(actions()).containsExactly(IncidentEventAction.RESOLVED);
    }

    @Test
    void doesNotCallTheAiWhenTheSolutionIsTooShort() throws Exception {
        mockMvc.perform(
                        post("/api/incidents/{id}/resolution", incident.getId())
                                .header(USER_HEADER, technician.getId())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"solution\": \"corta\"}"))
                .andExpect(status().isUnprocessableEntity());

        verifyNoInteractions(aiClient);
        assertThat(incidentRepository.findById(incident.getId()).orElseThrow().getKnowledgeStatus())
                .isNull();
    }
}
