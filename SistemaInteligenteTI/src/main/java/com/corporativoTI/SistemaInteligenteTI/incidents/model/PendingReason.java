package com.corporativoTI.SistemaInteligenteTI.incidents.model;

/** Motivo por el que un incidente recién registrado quedó pendiente de clasificar (RF-3, RF-4). */
public enum PendingReason {
    /** La IA contestó que el texto no permite clasificar el incidente. */
    INSUFFICIENT_INFORMATION,
    /** Plazo agotado, servicio caído, respuesta inválida o fuera de catálogo. */
    AI_FAILED
}
