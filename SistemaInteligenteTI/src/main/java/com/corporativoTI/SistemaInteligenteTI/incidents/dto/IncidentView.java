package com.corporativoTI.SistemaInteligenteTI.incidents.dto;

/** Vistas del listado, admitidas en el parámetro {@code view} (RF-8). */
public enum IncidentView {
    /** Registrados, Asignados y En progreso. */
    ACTIVE,
    /** Resueltos y Cerrados sin solución. */
    FINISHED,
    /** Todos los estados; equivale a no indicar vista. */
    ALL
}
