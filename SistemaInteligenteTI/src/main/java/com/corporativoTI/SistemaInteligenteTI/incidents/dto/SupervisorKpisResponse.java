package com.corporativoTI.SistemaInteligenteTI.incidents.dto;

import com.corporativoTI.SistemaInteligenteTI.users.model.Role;

/** Indicadores del supervisor sobre todos los incidentes (RF-15). */
public record SupervisorKpisResponse(
        Role role,
        long open,
        long openLast7Days,
        long inProgress,
        long inProgressHighPriority,
        long resolvedThisMonth,
        long pendingClassification)
        implements IncidentKpisResponse {}
