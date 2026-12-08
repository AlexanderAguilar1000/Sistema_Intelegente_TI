package com.corporativoTI.SistemaInteligenteTI.incidents.service;

import static com.corporativoTI.SistemaInteligenteTI.incidents.repository.IncidentSpecifications.hasPriority;
import static com.corporativoTI.SistemaInteligenteTI.incidents.repository.IncidentSpecifications.open;
import static com.corporativoTI.SistemaInteligenteTI.incidents.repository.IncidentSpecifications.pendingClassification;
import static com.corporativoTI.SistemaInteligenteTI.incidents.repository.IncidentSpecifications.unassigned;
import static com.corporativoTI.SistemaInteligenteTI.incidents.repository.IncidentSpecifications.unindexed;

import com.corporativoTI.SistemaInteligenteTI.catalog.model.Priority;
import com.corporativoTI.SistemaInteligenteTI.incidents.dto.ActionCountsResponse;
import com.corporativoTI.SistemaInteligenteTI.incidents.dto.IncidentSummaryResponse;
import com.corporativoTI.SistemaInteligenteTI.incidents.model.Incident;
import com.corporativoTI.SistemaInteligenteTI.incidents.repository.IncidentRepository;
import com.corporativoTI.SistemaInteligenteTI.users.model.User;
import com.corporativoTI.SistemaInteligenteTI.users.service.RoleGuard;
import java.time.Clock;
import java.util.EnumMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Resumen del Panel del supervisor (RF-16). Cuenta en la base de datos con las mismas condiciones
 * que filtran el listado (RF-8), para que cada indicador signifique lo mismo en ambas pantallas.
 */
@Service
@RequiredArgsConstructor
public class IncidentSummaryService {

    private final IncidentRepository incidentRepository;
    private final RoleGuard roleGuard;
    private final Clock clock;

    @Transactional(readOnly = true)
    public IncidentSummaryResponse getSummary(User activeUser) {
        roleGuard.requireSupervisor(activeUser);//si es supervisor 
        Map<Priority, Long> priorityDistribution = openByPriority();//lista de prioridades con sus cantidades
        ActionCountsResponse actionCounts =
                new ActionCountsResponse(
                        count(unassigned()),/catidad de no asignado
                        priorityDistribution.get(Priority.HIGH),//incidentes con prioridad alta
                        count(pendingClassification()),//cantidad de pendiente de clasificación 
                        count(unindexed()));//cantidad de no indexado
        return new IncidentSummaryResponse(clock.instant(), actionCounts, priorityDistribution);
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

    private long count(Specification<Incident> conditions) {
        return incidentRepository.count(conditions);
    }
}
