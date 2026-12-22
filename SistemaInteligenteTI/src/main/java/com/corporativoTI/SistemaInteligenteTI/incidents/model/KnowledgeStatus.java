package com.corporativoTI.SistemaInteligenteTI.incidents.model;

/**
 * Revisión de la solución de un incidente resuelto antes de entrar al histórico (RF-13, D23). Es un
 * estado propio, no un estado del incidente. Debe coincidir con la restricción
 * {@code incidents_knowledge_status_valid} de la migración V4.
 */
public enum KnowledgeStatus {
    /** Solución escrita por el técnico y aún sin decisión del supervisor. */
    PENDING_REVIEW,
    /** Aprobada por el supervisor e indexada en el histórico. */
    INDEXED,
    /** Rechazada por el supervisor: nunca se indexa ni se recupera como caso similar. */
    REJECTED
}
