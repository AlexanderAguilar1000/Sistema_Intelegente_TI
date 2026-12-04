package com.corporativoTI.SistemaInteligenteTI.incidents.dto;

import com.corporativoTI.SistemaInteligenteTI.users.model.Role;

/** Indicadores del técnico, solo sobre los incidentes que tiene asignados (RF-15). */
public record TechnicianKpisResponse(
        Role role, long toStart, long inProgress, long resolvedThisMonth)
        implements IncidentKpisResponse {}
