package com.corporativoTI.SistemaInteligenteTI.incidents.dto;

import java.time.Instant;

/**
 * Respuesta de {@code POST /api/incidents} (RF-3, RF-4): el incidente registrado más el motivo por
 * el que quedó pendiente de clasificar. {@code pendingReason} es {@code null} si quedó clasificado,
 * {@code INSUFFICIENT_INFORMATION} si la IA dijo que el texto no permite clasificarlo y {@code
 * AI_FAILED} ante cualquier otro fallo. Solo viaja aquí: no se guarda ni aparece en el detalle ni
 * en el listado.
 */
public record IncidentRegistrationResponse(
        Long id,
        String title,
        String description,
        String status,
        String classificationStatus,
        String type,
        String priority,
        String area,
        Long createdBy,
        Long assignedTo,
        String assignedToName,
        Instant createdAt,
        String pendingReason) {}
