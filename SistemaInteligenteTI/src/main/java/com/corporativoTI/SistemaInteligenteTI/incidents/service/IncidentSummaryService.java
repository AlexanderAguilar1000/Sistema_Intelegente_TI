package com.corporativoTI.SistemaInteligenteTI.incidents.service;

import static com.corporativoTI.SistemaInteligenteTI.incidents.repository.IncidentSpecifications.hasPriority;
import static com.corporativoTI.SistemaInteligenteTI.incidents.repository.IncidentSpecifications.open;
import static com.corporativoTI.SistemaInteligenteTI.incidents.repository.IncidentSpecifications.pendingClassification;
import static com.corporativoTI.SistemaInteligenteTI.incidents.repository.IncidentSpecifications.unassigned;
import static com.corporativoTI.SistemaInteligenteTI.incidents.repository.IncidentSpecifications.pendingReview;

import com.corporativoTI.SistemaInteligenteTI.catalog.model.Priority;
import com.corporativoTI.SistemaInteligenteTI.incidents.dto.ActionCountsResponse;
import com.corporativoTI.SistemaInteligenteTI.incidents.dto.AttentionItemResponse;
import com.corporativoTI.SistemaInteligenteTI.incidents.dto.AttentionResponse;
import com.corporativoTI.SistemaInteligenteTI.incidents.dto.IncidentSummaryResponse;
import com.corporativoTI.SistemaInteligenteTI.incidents.model.AttentionReason;
import com.corporativoTI.SistemaInteligenteTI.incidents.model.ClassificationStatus;
import com.corporativoTI.SistemaInteligenteTI.incidents.model.Incident;
import com.corporativoTI.SistemaInteligenteTI.incidents.model.IncidentStatus;
import com.corporativoTI.SistemaInteligenteTI.incidents.model.WaitThresholds;
import com.corporativoTI.SistemaInteligenteTI.incidents.repository.IncidentRepository;
import com.corporativoTI.SistemaInteligenteTI.users.model.User;
import com.corporativoTI.SistemaInteligenteTI.users.service.RoleGuard;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Resumen del Panel del supervisor (RF-16). Cuenta en la base de datos con las mismas condiciones
 * que filtran el listado (RF-8), para que cada indicador signifique lo mismo en ambas pantallas.
 */
@Service
@RequiredArgsConstructor
@EnableConfigurationProperties(WaitThresholds.class)
public class IncidentSummaryService {

    private static final int MAX_ALERTS = 5;

    private final IncidentRepository incidentRepository;
    private final RoleGuard roleGuard;
    private final Clock clock;
    private final WaitThresholds waitThresholds;

    @Transactional(readOnly = true)
    public IncidentSummaryResponse getSummary(User activeUser) {
        roleGuard.requireSupervisor(activeUser);//si es supervisor 
        Map<Priority, Long> priorityDistribution = openByPriority();//lista de prioridades con sus cantidades
        ActionCountsResponse actionCounts =
                new ActionCountsResponse(
                        count(unassigned()),//catidad de no asignado
                        priorityDistribution.get(Priority.HIGH),//incidentes con prioridad alta
                        count(pendingClassification()),//cantidad de pendiente de clasificación 
                        count(pendingReview()));//soluciones pendientes de revisión del supervisor
        Instant now = clock.instant();
        return new IncidentSummaryResponse(
                now,
                actionCounts,//lista de prioridades de  incidentes con sus cantidad  ejemplo:prioridad  Alta  3
                attention(now),
                incidentRepository.countActiveByTechnician(),//lista de incidentes que tiene asignado o en progreso el tecnico
                priorityDistribution);
    }

    /**
     * Distribución por prioridad de los incidentes abiertos (RF-16): cuántos hay de prioridad Alta,
     * Media y Baja. Abiertos son los Registrados, Asignados y En progreso; los Resueltos y los
     * Cerrados sin solución no cuentan. Los pendientes de clasificación no tienen prioridad, así que
     * quedan fuera.
     *
     * <p>Hace una consulta de conteo por cada prioridad del catálogo, sin cargar los incidentes en
     * memoria. El resultado siempre trae todas las prioridades, también las que tienen cero, y en el
     * orden en que las declara {@link Priority}.
     *
     * <p>SQL, una vez por prioridad: {@code SELECT count(*) FROM incidents WHERE status IN
     * ('REGISTERED', 'ASSIGNED', 'IN_PROGRESS') AND priority = :priority}
     *
     * @return cantidad de incidentes abiertos de cada prioridad
     */
    private Map<Priority, Long> openByPriority() {
        Map<Priority, Long> distribution = new EnumMap<>(Priority.class);
        for (Priority priority : Priority.values()) {
            distribution.put(priority, count(open().and(hasPriority(priority))));
        }
        return distribution;//cantidad de incidentes abiertos por prioridad
    }

    /** Las alertas más urgentes y cuántas hay en total (RF-16). */
    //REVISAR ESTA PARTDE DE AQUI INSTANT
    //LISTA DE INCIDENTES que necesitan atención 
    private AttentionResponse attention(Instant now) {
        Page<Incident> alerts =
                incidentRepository.findNeedingAttention(//devuelve una lista de incidentes que necesitan atención 
                        now.minus(waitThresholds.of(Priority.HIGH)),
                        now.minus(waitThresholds.of(Priority.MEDIUM)),
                        now.minus(waitThresholds.of(Priority.LOW)),
                        PageRequest.of(0, MAX_ALERTS));
        return new AttentionResponse(
                alerts.getTotalElements(),
                alerts.stream().map(incident -> toAlert(incident, now)).toList());
    }//Stream una forma de procesar elementos 

    /** La espera de un Asignado cuenta desde su última asignación; la del resto, desde su alta. */
    private AttentionItemResponse toAlert(Incident incident, Instant now) {
        AttentionReason reason = reasonOf(incident);//si los incidentes estan pendiente de clasificación 
        Instant waitingSince =
                reason == AttentionReason.NOT_STARTED
                        ? incident.getAssignedAt()
                        : incident.getCreatedAt();
        return new AttentionItemResponse(
                incident.getId(),
                codeOf(incident),
                incident.getTitle(),
                incident.getPriority(),
                reason,
                Duration.between(waitingSince, now).toHours());
    }

    private static AttentionReason reasonOf(Incident incident) {
        if (incident.getClassificationStatus() == ClassificationStatus.PENDING) {
            return AttentionReason.PENDING_CLASSIFICATION;
        }
        return incident.getStatus() == IncidentStatus.ASSIGNED
                ? AttentionReason.NOT_STARTED
                : AttentionReason.UNASSIGNED;
    }

    /** Código visible {@code INC-AAAA-NNNN}, el mismo que muestran el listado y el detalle. */
    private String codeOf(Incident incident) {
        int year = incident.getCreatedAt().atZone(clock.getZone()).getYear();
        return "INC-%d-%04d".formatted(year, incident.getId());
    }

    private long count(Specification<Incident> conditions) {
        return incidentRepository.count(conditions);
    }
}
