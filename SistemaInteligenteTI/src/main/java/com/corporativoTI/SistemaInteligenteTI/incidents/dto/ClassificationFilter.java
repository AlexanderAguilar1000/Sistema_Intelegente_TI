package com.corporativoTI.SistemaInteligenteTI.incidents.dto;

/**
 * Valores admitidos en el parámetro {@code classification} del listado (RF-8). Solo se filtran los
 * pendientes, que son los únicos que el supervisor no puede asignar.
 */
public enum ClassificationFilter {
    PENDING
}
