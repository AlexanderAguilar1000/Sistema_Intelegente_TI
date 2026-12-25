package com.corporativoTI.SistemaInteligenteTI.incidents.dto;

import java.time.Instant;

/**
 * Respuesta de {@code POST /api/incidents/{id}/classification/retry} (RF-4): el detalle del
 * incidente más {@code pendingReason}, con los mismos valores que en el registro ({@code null},
 * {@code INSUFFICIENT_INFORMATION} o {@code AI_FAILED}). No se guarda ni aparece en el detalle ni
 * en el listado.
 */
public record IncidentRetryResponse(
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
        Long assignedBy,
        String solution,
        String closureReason,
        Instant createdAt,
        Instant assignedAt,
        Instant startedAt,
        Instant closedAt,
        boolean indexed,
        String knowledgeStatus,
        String pendingReason) {}
