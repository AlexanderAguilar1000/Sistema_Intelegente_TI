export type Priority = 'Alta' | 'Media' | 'Baja';
export type IncidentType = 'Bug' | 'Rendimiento' | 'Acceso' | 'Hardware' | 'Red' | 'Configuración';
export type TechArea = 'Infraestructura' | 'Aplicaciones' | 'Base de datos' | 'Seguridad' | 'Soporte a usuario';
export type IncidentStatus = 'Registrado' | 'Asignado' | 'En progreso' | 'Resuelto' | 'Cerrado sin solución';

/** Forma de cada incidente en GET /api/incidents (enums como códigos del backend). */
export interface IncidentApiResponse {
  id: number;
  title: string;
  description: string;
  status: string;
  classificationStatus: string;
  type: string | null;
  priority: string | null;
  area: string | null;
  createdBy: number;
  assignedTo: number | null;
  assignedToName: string | null;
  createdAt: string;
  /** Solo viene en la respuesta del registro (POST /api/incidents); el listado no lo incluye. */
  pendingReason?: PendingReason | null;
}

/** Motivo por el que un incidente quedó pendiente al registrarlo o al reintentar (RF-3, RF-4). */
export type PendingReason = 'INSUFFICIENT_INFORMATION' | 'AI_FAILED';

/** Cuerpo de GET /api/incidents: una página del listado. Los totales cuentan todas las páginas. */
export interface IncidentListApiResponse {
  incidents: IncidentApiResponse[];
  empty: boolean;
  message: string | null;
  /** Empieza en 0. */
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

/** Incidente listo para la vista (etiquetas en español). */
export interface Incident {
  id: number;
  /** Código visible, formato INC-AAAA-NNNN. */
  code: string;
  title: string;
  description: string;
  status: IncidentStatus;
  type?: IncidentType;
  priority?: Priority;
  area?: TechArea;
  /** Fecha ISO */
  createdAt: string;
  assignedToName?: string;
  /** Sin tipo/prioridad/área todavía */
  pendingClassification: boolean;
  /** Motivo del pendiente que devolvió el registro o el reintento; la interfaz solo lo traduce a texto. */
  pendingReason?: PendingReason | null;
}

/** Revisión del supervisor sobre la solución antes de indexarla (RF-13). */
export type KnowledgeStatus = 'PENDING_REVIEW' | 'INDEXED' | 'REJECTED';

/** Cuerpo de GET /api/incidents/{id} (enums como códigos del backend). */
export interface IncidentDetailApiResponse {
  id: number;
  title: string;
  description: string;
  status: string;
  classificationStatus: string;
  type: string | null;
  priority: string | null;
  area: string | null;
  createdBy: number;
  assignedTo: number | null;
  assignedBy: number | null;
  solution: string | null;
  closureReason: string | null;
  createdAt: string;
  assignedAt: string | null;
  startedAt: string | null;
  closedAt: string | null;
  /** Revisión de la solución (RF-13); nulo mientras el incidente no esté Resuelto. */
  knowledgeStatus?: string | null;
  /** Solo viene en la respuesta del reintento de clasificación; GET /api/incidents/{id} no lo incluye. */
  pendingReason?: PendingReason | null;
}

/** Detalle de un incidente (vista S2). El backend envía ids de usuario, no nombres. */
export interface IncidentDetail extends Incident {
  createdBy: number;
  assignedTo?: number;
  assignedBy?: number;
  /** "Clasificado por IA" | "Corregida manualmente"; sin valor si está pendiente. */
  classificationSource?: string;
  solution?: string;
  closureReason?: string;
  assignedAt?: string;
  startedAt?: string;
  closedAt?: string;
  /** Estado de la solución; solo existe en incidentes Resueltos. */
  knowledgeStatus?: KnowledgeStatus;
}

/** Incidente similar usado como referencia (POST /api/incidents/{id}/analysis). `score` va de 0 a 1. */
export interface AnalysisReference {
  incidentId: number;
  title: string;
  score: number;
}

/** Respuesta de POST /api/incidents/{id}/analysis. `grounded` = la IA se apoyó en casos similares reales. */
export interface IncidentAnalysis {
  grounded: boolean;
  steps: string[];
  references: AnalysisReference[];
}

/** Motivos de cierre sin solución; coinciden con el enum ClosureReason del backend. */
export type ClosureReason = 'DUPLICATE' | 'NOT_REPRODUCIBLE' | 'DISCARDED';

export const CLOSURE_REASONS: { value: ClosureReason; label: string; description: string }[] = [
  { value: 'DUPLICATE', label: 'Duplicado', description: 'Ya existe otro incidente que reporta el mismo problema.' },
  { value: 'NOT_REPRODUCIBLE', label: 'No reproducible', description: 'No fue posible reproducir el problema reportado.' },
  { value: 'DISCARDED', label: 'Descartado', description: 'El reporte no procede o ya no es necesario atenderlo.' },
];

/** Cuerpo de PATCH /api/incidents/{id}/classification (códigos de catálogo del backend). */
export interface ClassifyIncidentBody {
  type: string;
  priority: string;
  area: string;
}

/** Valores elegidos en el diálogo "Corregir clasificación" (etiquetas en español). */
export interface ClassificationValues {
  type: IncidentType;
  priority: Priority;
  area: TechArea;
}

export const INCIDENT_TYPES: IncidentType[] = ['Bug', 'Rendimiento', 'Acceso', 'Hardware', 'Red', 'Configuración'];
export const PRIORITIES: Priority[] = ['Alta', 'Media', 'Baja'];
export const TECH_AREAS: TechArea[] = ['Infraestructura', 'Aplicaciones', 'Base de datos', 'Seguridad', 'Soporte a usuario'];

/** Cuerpo de GET /api/incidents/kpis para el supervisor (RF-15). */
export interface SupervisorKpisApiResponse {
  role: 'SUPERVISOR';
  open: number;
  openLast7Days: number;
  inProgress: number;
  inProgressHighPriority: number;
  resolvedThisMonth: number;
  pendingClassification: number;
}

/** El mismo recurso para el técnico: solo cuenta sus incidentes. */
export interface TechnicianKpisApiResponse {
  role: 'TECHNICIAN';
  toStart: number;
  inProgress: number;
  resolvedThisMonth: number;
}

export type IncidentKpisApiResponse = SupervisorKpisApiResponse | TechnicianKpisApiResponse;

export interface IncidentKpi {
  label: string;
  value: string;
  helper: string;
  icon: 'clipboard-list' | 'activity' | 'shield-check' | 'alert-circle' | 'user-check';
  tone: 'blue' | 'amber' | 'green' | 'red';
}

export type StatusFilter = 'all' | IncidentStatus;
/** Pestañas del listado: en curso, terminados o todos (RF-8). Coincide con `view` del backend. */
export type IncidentView = 'ACTIVE' | 'FINISHED' | 'ALL';
export type PriorityFilter = 'all' | Priority;
