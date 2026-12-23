/** Motivos por los que un incidente aparece en "Requiere atención" (RF-16). */
export type AttentionReason = 'PENDING_CLASSIFICATION' | 'UNASSIGNED' | 'NOT_STARTED';

/** Indicadores de acción del Panel, tal como los calcula el backend. */
export interface ActionCountsApiResponse {
  unassigned: number;
  highPriorityOpen: number;
  pendingClassification: number;
  pendingReview: number;
}

export interface AttentionItemApiResponse {
  id: number;
  code: string;
  title: string;
  /** Nulo en los pendientes de clasificación. */
  priority: string | null;
  reason: AttentionReason;
  waitingHours: number;
}

export interface TechnicianLoadApiResponse {
  technicianId: number;
  fullName: string;
  area: string;
  /** Incidentes Asignados o En progreso. */
  activeIncidents: number;
}

/** Cuerpo de GET /api/incidents/summary (RF-16): solo supervisor. */
export interface IncidentSummaryApiResponse {
  generatedAt: string;
  actionCounts: ActionCountsApiResponse;
  attention: {
    /** Todas las alertas, aunque en `items` solo lleguen las más urgentes. */
    total: number;
    items: AttentionItemApiResponse[];
  };
  technicianLoad: TechnicianLoadApiResponse[];
  /** Abiertos clasificados por código de prioridad (HIGH, MEDIUM, LOW). */
  priorityDistribution: Record<string, number>;
}
