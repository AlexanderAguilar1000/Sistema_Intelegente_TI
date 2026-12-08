package com.corporativoTI.SistemaInteligenteTI.incidents.dto;

import com.corporativoTI.SistemaInteligenteTI.catalog.model.Area;

/**
 * Carga de un técnico en el Panel del supervisor (RF-16).
 *
 * @param technicianId identificador del técnico
 * @param fullName nombre del técnico
 * @param area área a la que pertenece
 * @param activeIncidents incidentes que tiene Asignados o En progreso
 */
public record TechnicianLoadResponse(
        Long technicianId, String fullName, Area area, long activeIncidents) {}
