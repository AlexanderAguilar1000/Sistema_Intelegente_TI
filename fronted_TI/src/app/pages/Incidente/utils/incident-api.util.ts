import {
  Incident,
  IncidentApiResponse,
  IncidentDetail,
  IncidentDetailApiResponse,
  IncidentStatus,
  KnowledgeStatus,
  IncidentType,
  PendingReason,
  Priority,
  TechArea,
} from '../models/incident.model';

export const STATUS_LABEL: Record<string, IncidentStatus> = {
  REGISTERED: 'Registrado',
  ASSIGNED: 'Asignado',
  IN_PROGRESS: 'En progreso',
  RESOLVED: 'Resuelto',
  CLOSED_WITHOUT_SOLUTION: 'Cerrado sin solución',
};

export const PRIORITY_LABEL: Record<string, Priority> = {
  HIGH: 'Alta',
  MEDIUM: 'Media',
  LOW: 'Baja',
};

const TYPE_LABEL: Record<string, IncidentType> = {
  BUG: 'Bug',
  PERFORMANCE: 'Rendimiento',
  ACCESS: 'Acceso',
  HARDWARE: 'Hardware',
  NETWORK: 'Red',
  CONFIGURATION: 'Configuración',
};

export const AREA_LABEL: Record<string, TechArea> = {
  INFRASTRUCTURE: 'Infraestructura',
  APPLICATIONS: 'Aplicaciones',
  DATABASE: 'Base de datos',
  SECURITY: 'Seguridad',
  USER_SUPPORT: 'Soporte a usuario',
};

/** Etiqueta en español -> código de catálogo del backend (inverso de los mapas anteriores). */
function invert<T extends string>(labels: Record<string, T>): Record<T, string> {
  return Object.fromEntries(Object.entries(labels).map(([code, label]) => [label, code])) as Record<T, string>;
}

export const STATUS_CODE = invert(STATUS_LABEL);
export const TYPE_CODE = invert(TYPE_LABEL);
export const PRIORITY_CODE = invert(PRIORITY_LABEL);
export const AREA_CODE = invert(AREA_LABEL);

/** 412 + 2024 -> "INC-2024-0412". */
export function toIncidentCode(id: number, createdAt: string): string {
  const year = new Date(createdAt).getFullYear();
  return `INC-${year}-${String(id).padStart(4, '0')}`;
}

export function toIncident(dto: IncidentApiResponse): Incident {
  return {
    id: dto.id,
    code: toIncidentCode(dto.id, dto.createdAt),
    title: dto.title,
    description: dto.description,
    status: STATUS_LABEL[dto.status] ?? 'Registrado',
    type: dto.type ? TYPE_LABEL[dto.type] : undefined,
    priority: dto.priority ? PRIORITY_LABEL[dto.priority] : undefined,
    area: dto.area ? AREA_LABEL[dto.area] : undefined,
    createdAt: dto.createdAt,
    assignedToName: dto.assignedToName ?? undefined,
    pendingClassification: dto.classificationStatus === 'PENDING',
    pendingReason: dto.pendingReason ?? null,
  };
}

/** Texto del aviso de pendiente según el código del backend; la interfaz no decide el motivo. */
export function pendingNotice(code: string, reason: PendingReason | null | undefined): string {
  return reason === 'INSUFFICIENT_INFORMATION'
    ? `Se ha creado el incidente ${code}. La descripción no tiene detalle suficiente para clasificarlo.`
    : `Se ha creado el incidente ${code}, pendiente de clasificación.`;
}

/** Aviso del detalle cuando el reintento sigue pendiente (RF-4); sin código no hay aviso. */
export function retryNotice(reason: PendingReason | null | undefined): string | null {
  if (!reason) return null;
  return reason === 'INSUFFICIENT_INFORMATION'
    ? 'La descripción no tiene detalle suficiente para clasificarlo.'
    : 'La IA no pudo clasificar el incidente. Puedes reintentar o clasificarlo a mano.';
}

const CLASSIFICATION_SOURCE_LABEL: Record<string, string> = {
  AI_CLASSIFIED: 'Clasificado por IA',
  MANUALLY_CORRECTED: 'Corregida manualmente',
};

export function toIncidentDetail(dto: IncidentDetailApiResponse): IncidentDetail {
  return {
    id: dto.id,
    code: toIncidentCode(dto.id, dto.createdAt),
    title: dto.title,
    description: dto.description,
    status: STATUS_LABEL[dto.status] ?? 'Registrado',
    type: dto.type ? TYPE_LABEL[dto.type] : undefined,
    priority: dto.priority ? PRIORITY_LABEL[dto.priority] : undefined,
    area: dto.area ? AREA_LABEL[dto.area] : undefined,
    createdAt: dto.createdAt,
    pendingClassification: dto.classificationStatus === 'PENDING',
    classificationSource: CLASSIFICATION_SOURCE_LABEL[dto.classificationStatus],
    createdBy: dto.createdBy,
    assignedTo: dto.assignedTo ?? undefined,
    assignedBy: dto.assignedBy ?? undefined,
    solution: dto.solution ?? undefined,
    closureReason: dto.closureReason ?? undefined,
    assignedAt: dto.assignedAt ?? undefined,
    startedAt: dto.startedAt ?? undefined,
    closedAt: dto.closedAt ?? undefined,
    knowledgeStatus: (dto.knowledgeStatus as KnowledgeStatus | null | undefined) ?? undefined,
    pendingReason: dto.pendingReason ?? null,
  };
}
