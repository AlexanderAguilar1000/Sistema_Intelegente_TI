import { ParamMap, Params } from '@angular/router';
import { PriorityFilter, StatusFilter } from '../models/incident.model';
import { PRIORITY_CODE, PRIORITY_LABEL, STATUS_CODE, STATUS_LABEL } from './incident-api.util';

/** Filtros del listado (RF-8). Los aplica el backend; aquí solo se transportan. */
export interface IncidentFilters {
  /** Empieza en 0. */
  page: number;
  priority: PriorityFilter;
  status: StatusFilter;
  /** Texto buscado en el título o el código. */
  q: string;
  pendingClassification: boolean;
  unassigned: boolean;
  unindexed: boolean;
  /** Ni Resueltos ni Cerrados. */
  open: boolean;
}

export const DEFAULT_FILTERS: IncidentFilters = {
  page: 0,
  priority: 'all',
  status: 'all',
  q: '',
  pendingClassification: false,
  unassigned: false,
  unindexed: false,
  open: false,
};

/** Etiqueta de un código de la URL; 'all' si falta o no se reconoce. */
function labelOf<T extends string>(labels: Record<string, T>, code: string | null): T | 'all' {
  return code && Object.hasOwn(labels, code) ? labels[code] : 'all';
}

export function filtersFromParams(params: ParamMap): IncidentFilters {
  const page = Number(params.get('page'));
  return {
    page: Number.isInteger(page) && page > 0 ? page : 0,
    priority: labelOf(PRIORITY_LABEL, params.get('priority')),
    status: labelOf(STATUS_LABEL, params.get('status')),
    q: params.get('q')?.trim() ?? '',
    pendingClassification: params.get('classification') === 'PENDING',
    unassigned: params.get('unassigned') === 'true',
    unindexed: params.get('unindexed') === 'true',
    open: params.get('open') === 'true',
  };
}

/**
 * Parámetros de consulta con los nombres y códigos del backend, que son los mismos en la URL de la
 * pantalla y en GET /api/incidents. Los filtros sin aplicar no aparecen.
 */
export function filtersToParams(filters: IncidentFilters): Params {
  const params: Params = {};
  if (filters.page > 0) params['page'] = String(filters.page);
  if (filters.priority !== 'all') params['priority'] = PRIORITY_CODE[filters.priority];
  if (filters.status !== 'all') params['status'] = STATUS_CODE[filters.status];
  if (filters.q) params['q'] = filters.q;
  if (filters.pendingClassification) params['classification'] = 'PENDING';
  if (filters.unassigned) params['unassigned'] = 'true';
  if (filters.unindexed) params['unindexed'] = 'true';
  if (filters.open) params['open'] = 'true';
  return params;
}
