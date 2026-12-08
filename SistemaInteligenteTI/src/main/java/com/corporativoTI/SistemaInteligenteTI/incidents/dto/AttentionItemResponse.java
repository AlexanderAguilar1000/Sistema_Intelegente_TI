package com.corporativoTI.SistemaInteligenteTI.incidents.dto;

import com.corporativoTI.SistemaInteligenteTI.catalog.model.Priority;
import com.corporativoTI.SistemaInteligenteTI.incidents.model.AttentionReason;

/**
 * Una alerta de "Requiere atención" (RF-16). La prioridad viaja nula en los pendientes de
 * clasificación; el texto visible lo compone la interfaz con el motivo y las horas.
 *
 * @param waitingHours horas completas de espera
 */
public record AttentionItemResponse(
        Long id,
        String code,
        String title,
        Priority priority,
        AttentionReason reason,
        long waitingHours) {}
