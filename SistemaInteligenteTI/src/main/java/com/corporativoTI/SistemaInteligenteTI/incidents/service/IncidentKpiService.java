package com.corporativoTI.SistemaInteligenteTI.incidents.service;

import static com.corporativoTI.SistemaInteligenteTI.incidents.repository.IncidentSpecifications.assignedTo;
import static com.corporativoTI.SistemaInteligenteTI.incidents.repository.IncidentSpecifications.createdSince;
import static com.corporativoTI.SistemaInteligenteTI.incidents.repository.IncidentSpecifications.hasPriority;
import static com.corporativoTI.SistemaInteligenteTI.incidents.repository.IncidentSpecifications.hasStatus;
import static com.corporativoTI.SistemaInteligenteTI.incidents.repository.IncidentSpecifications.open;
import static com.corporativoTI.SistemaInteligenteTI.incidents.repository.IncidentSpecifications.pendingClassification;
import static com.corporativoTI.SistemaInteligenteTI.incidents.repository.IncidentSpecifications.resolvedBetween;

import com.corporativoTI.SistemaInteligenteTI.catalog.model.Priority;
import com.corporativoTI.SistemaInteligenteTI.incidents.dto.IncidentKpisResponse;
import com.corporativoTI.SistemaInteligenteTI.incidents.dto.SupervisorKpisResponse;
import com.corporativoTI.SistemaInteligenteTI.incidents.dto.TechnicianKpisResponse;
import com.corporativoTI.SistemaInteligenteTI.incidents.model.Incident;
import com.corporativoTI.SistemaInteligenteTI.incidents.model.IncidentStatus;
import com.corporativoTI.SistemaInteligenteTI.incidents.repository.IncidentRepository;
import com.corporativoTI.SistemaInteligenteTI.users.model.Role;
import com.corporativoTI.SistemaInteligenteTI.users.model.User;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Indicadores de volumen según el rol del usuario activo (RF-15). Cada valor es un conteo en la
 * base de datos sobre todos los incidentes que el usuario puede ver, con la hora del servidor (D16).
 */
@Service
@RequiredArgsConstructor
public class IncidentKpiService {

    private static final Duration RECENT_WINDOW = Duration.ofDays(7);

    private final IncidentRepository incidentRepository;
    private final Clock clock;

    @Transactional(readOnly = true)
    public IncidentKpisResponse getKpis(User activeUser) {
        return activeUser.getRole() == Role.SUPERVISOR
                ? supervisorKpis()
                : technicianKpis(activeUser);
    }

    private SupervisorKpisResponse supervisorKpis() {
        Specification<Incident> inProgress = hasStatus(IncidentStatus.IN_PROGRESS);
        return new SupervisorKpisResponse(
                Role.SUPERVISOR,
                count(open()),
                count(open().and(createdSince(clock.instant().minus(RECENT_WINDOW)))),
                count(inProgress),
                count(inProgress.and(hasPriority(Priority.HIGH))),
                count(resolvedThisMonth()),
                count(pendingClassification()));
    }

    private TechnicianKpisResponse technicianKpis(User technician) {
        Specification<Incident> own = assignedTo(technician);
        return new TechnicianKpisResponse(
                Role.TECHNICIAN,
                count(own.and(hasStatus(IncidentStatus.ASSIGNED))),
                count(own.and(hasStatus(IncidentStatus.IN_PROGRESS))),
                count(own.and(resolvedThisMonth())));
    }

    /** Resueltos en el mes en curso, según la zona horaria del reloj del servidor. */
    private Specification<Incident> resolvedThisMonth() {
        LocalDate firstDay = LocalDate.now(clock).withDayOfMonth(1);
        return resolvedBetween(startOf(firstDay), startOf(firstDay.plusMonths(1)));
    }

    private Instant startOf(LocalDate day) {
        return day.atStartOfDay(clock.getZone()).toInstant();
    }

    private long count(Specification<Incident> conditions) {
        return incidentRepository.count(conditions);
    }
}
