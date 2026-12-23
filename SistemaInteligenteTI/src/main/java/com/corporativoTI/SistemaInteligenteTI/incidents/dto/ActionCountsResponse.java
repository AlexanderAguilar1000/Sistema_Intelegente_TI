package com.corporativoTI.SistemaInteligenteTI.incidents.dto;

/** Indicadores de acción del Panel del supervisor (RF-16). */
public record ActionCountsResponse(
        long unassigned,
        long highPriorityOpen,
        long pendingClassification,
        long pendingReview) {}
