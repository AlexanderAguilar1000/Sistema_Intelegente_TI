package com.corporativoTI.SistemaInteligenteTI.incidents.dto;

import com.corporativoTI.SistemaInteligenteTI.catalog.model.Priority;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Resumen del Panel del supervisor (RF-16).
 *
 * @param generatedAt hora del servidor en que se calcularon los valores
 * @param actionCounts indicadores de acción
 * @param attention alertas de "Requiere atención"
 * @param technicianLoad todos los técnicos con sus incidentes activos, incluidos los que tienen cero
 * @param priorityDistribution abiertos clasificados de cada prioridad, incluidas las que tienen cero
 */
public record IncidentSummaryResponse(
        Instant generatedAt,
        ActionCountsResponse actionCounts,
        AttentionResponse attention,
        List<TechnicianLoadResponse> technicianLoad,
        Map<Priority, Long> priorityDistribution) {}
