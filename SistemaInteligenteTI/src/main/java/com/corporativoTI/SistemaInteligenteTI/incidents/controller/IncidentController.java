package com.corporativoTI.SistemaInteligenteTI.incidents.controller;

import com.corporativoTI.SistemaInteligenteTI.catalog.model.Priority;
import com.corporativoTI.SistemaInteligenteTI.incidents.dto.AssignIncidentRequest;
import com.corporativoTI.SistemaInteligenteTI.incidents.dto.ClassificationFilter;
import com.corporativoTI.SistemaInteligenteTI.incidents.dto.ClassifyIncidentRequest;
import com.corporativoTI.SistemaInteligenteTI.incidents.dto.CloseIncidentRequest;
import com.corporativoTI.SistemaInteligenteTI.incidents.dto.CreateIncidentRequest;
import com.corporativoTI.SistemaInteligenteTI.incidents.dto.IncidentDetailResponse;
import com.corporativoTI.SistemaInteligenteTI.incidents.dto.IncidentKpisResponse;
import com.corporativoTI.SistemaInteligenteTI.incidents.dto.IncidentListFilter;
import com.corporativoTI.SistemaInteligenteTI.incidents.dto.IncidentListResponse;
import com.corporativoTI.SistemaInteligenteTI.incidents.dto.IncidentRegistrationResponse;
import com.corporativoTI.SistemaInteligenteTI.incidents.dto.IncidentRetryResponse;
import com.corporativoTI.SistemaInteligenteTI.incidents.dto.IncidentSummaryResponse;
import com.corporativoTI.SistemaInteligenteTI.incidents.dto.IncidentView;
import com.corporativoTI.SistemaInteligenteTI.incidents.dto.ResolveIncidentRequest;
import com.corporativoTI.SistemaInteligenteTI.incidents.dto.IncidentAnalysisResponse;
import com.corporativoTI.SistemaInteligenteTI.incidents.service.IncidentAnalysisService;
import com.corporativoTI.SistemaInteligenteTI.incidents.service.IncidentKpiService;
import com.corporativoTI.SistemaInteligenteTI.incidents.service.IncidentService;
import com.corporativoTI.SistemaInteligenteTI.incidents.service.IncidentSummaryService;
import com.corporativoTI.SistemaInteligenteTI.incidents.model.IncidentStatus;
import com.corporativoTI.SistemaInteligenteTI.users.model.User;
import com.corporativoTI.SistemaInteligenteTI.users.web.ActiveUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Registro (RF-3), listado paginado y filtrado (RF-8), indicadores (RF-15), resumen del Panel (RF-16), detalle (RF-9) y clasificación manual (RF-6) de incidentes. */
@RestController
@RequestMapping("/api/incidents")
@RequiredArgsConstructor
public class IncidentController {

    private final IncidentService incidentService;
    private final IncidentAnalysisService incidentAnalysisService;
    private final IncidentKpiService incidentKpiService;
    private final IncidentSummaryService incidentSummaryService;

    @PostMapping("/{id}/analysis")
    public IncidentAnalysisResponse analyzeIncident(
            @ActiveUser User activeUser, @PathVariable Long id) {
        return incidentAnalysisService.analyze(activeUser, id);
    }


    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public IncidentRegistrationResponse registerIncident(
            @ActiveUser User activeUser, @RequestBody CreateIncidentRequest request) {
        return incidentService.registerIncident(activeUser, request);
    }

    @GetMapping
    public IncidentListResponse listIncidents(
            @ActiveUser User activeUser,
            @RequestParam(required = false) Priority priority,
            @RequestParam(required = false) IncidentStatus status,
            @RequestParam(required = false) ClassificationFilter classification,//para que clasifique los pendientes
            @RequestParam(defaultValue = "false") boolean unassigned,
            @RequestParam(defaultValue = "false") boolean pendingReview,
            @RequestParam(defaultValue = "false") boolean open,
            @RequestParam(name = "q", required = false) String query,
            @RequestParam(required = false) IncidentView view,//le envio el filtro ACTIVO , FINALIZADO o TODOS
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        IncidentListFilter filter =
                new IncidentListFilter(
                        priority, status, classification, unassigned, pendingReview, open, query, view);
        return incidentService.listIncidents(activeUser, filter, page, size);
    }

    @GetMapping("/kpis")
    public IncidentKpisResponse getKpis(@ActiveUser User activeUser) {
        return incidentKpiService.getKpis(activeUser);
    }

    @GetMapping("/summary")
    public IncidentSummaryResponse getSummary(@ActiveUser User activeUser) {
        return incidentSummaryService.getSummary(activeUser);
    }

    @GetMapping("/{id}")
    public IncidentDetailResponse getIncident(@ActiveUser User activeUser, @PathVariable Long id) {
        return incidentService.getIncident(activeUser, id);
    }

    @PatchMapping("/{id}/classification")
    public IncidentDetailResponse classifyIncident(
            @ActiveUser User activeUser,
            @PathVariable Long id,//id del incidente 
            @RequestBody ClassifyIncidentRequest request) {//incidente cambio
        return incidentService.classifyManually(activeUser, id, request);
    }

    @PostMapping("/{id}/classification/retry")
    public IncidentRetryResponse retryClassification(
            @ActiveUser User activeUser, @PathVariable Long id) {
        return incidentService.retryClassification(activeUser, id);
    }

    @PostMapping("/{id}/solution/approval")
    public IncidentDetailResponse approveSolution(@ActiveUser User activeUser, @PathVariable Long id) {
        return incidentService.approveSolution(activeUser, id);
    }

    @PostMapping("/{id}/solution/rejection")
    public IncidentDetailResponse rejectSolution(@ActiveUser User activeUser, @PathVariable Long id) {
        return incidentService.rejectSolution(activeUser, id);
    }

    @PostMapping("/{id}/start")
    public IncidentDetailResponse startIncident(@ActiveUser User activeUser, @PathVariable Long id) {
        return incidentService.startIncident(activeUser, id);
    }

    @PostMapping("/{id}/resolution")
    public IncidentDetailResponse resolveIncident(
            @ActiveUser User activeUser, @PathVariable Long id, @RequestBody ResolveIncidentRequest request) {
        return incidentService.resolveIncident(activeUser, id, request);
    }

    @PostMapping("/{id}/closure")
    public IncidentDetailResponse closeIncident(
            @ActiveUser User activeUser, @PathVariable Long id, @RequestBody CloseIncidentRequest request) {
        return incidentService.closeWithoutSolution(activeUser, id, request);
    }

    @PutMapping("/{id}/assignment")
    public IncidentDetailResponse assignIncident(
            @ActiveUser User activeUser, @PathVariable Long id, @RequestBody AssignIncidentRequest request) {
        return incidentService.assignIncident(activeUser, id, request);
    }
}
