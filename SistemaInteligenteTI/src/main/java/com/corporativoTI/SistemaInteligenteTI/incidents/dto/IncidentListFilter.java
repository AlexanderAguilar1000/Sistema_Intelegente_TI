package com.corporativoTI.SistemaInteligenteTI.incidents.dto;

import com.corporativoTI.SistemaInteligenteTI.catalog.model.Priority;
import com.corporativoTI.SistemaInteligenteTI.incidents.model.IncidentStatus;

/**
 * Filtros pedidos en el listado (RF-8). Se combinan entre sí; un valor nulo, {@code false} o un
 * texto en blanco significa que ese filtro no se aplica.
 *
 * @param unassigned solo los registrados y ya clasificados
 * @param pendingReview solo los resueltos con la solución pendiente de revisión del supervisor
 * @param open solo los incidentes abiertos, es decir, ni Resueltos ni Cerrados
 * @param query texto a buscar en el título o el código
 * @param view vista del listado; nula equivale a {@link IncidentView#ALL}
 */
public record IncidentListFilter(
        Priority priority,
        IncidentStatus status,
        ClassificationFilter classification,
        boolean unassigned,
        boolean pendingReview,
        boolean open,
        String query,
        IncidentView view) {}
