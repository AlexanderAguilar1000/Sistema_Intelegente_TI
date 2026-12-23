import { ParamMap, Params } from '@angular/router';
import { IncidentStatus, IncidentView, PriorityFilter, StatusFilter } from '../models/incident.model';
import { PRIORITY_CODE, PRIORITY_LABEL, STATUS_CODE, STATUS_LABEL } from './incident-api.util';

/** Filtros del listado (RF-8). Los aplica el backend; aquí solo se transportan. */
export interface IncidentFilters {
  /** Pestaña del listado. Activos por defecto. */
  view: IncidentView;
  /** Empieza en 0. */
  page: number;
  priority: PriorityFilter;
  status: StatusFilter;
  /** Texto buscado en el título o el código. */
  q: string;
  pendingClassification: boolean;
  unassigned: boolean;
  pendingReview: boolean;
  /** Ni Resueltos ni Cerrados. */
  open: boolean;
}

export const DEFAULT_FILTERS: IncidentFilters = {
  view: 'ACTIVE',
  page: 0,
  priority: 'all',
  status: 'all',
  q: '',
  pendingClassification: false,
  unassigned: false,
  pendingReview: false,
  open: false,
};

const VIEWS: readonly IncidentView[] = ['ACTIVE', 'FINISHED', 'ALL'];

const FINISHED_STATUSES: IncidentStatus[] = ['Resuelto', 'Cerrado sin solución'];

/** Estados que contiene cada pestaña; la de Todos los tiene todos. */
const VIEW_STATUSES: Record<IncidentView, IncidentStatus[]> = {
  ACTIVE: ['Registrado', 'Asignado', 'En progreso'],
  FINISHED: FINISHED_STATUSES,
  ALL: [...['Registrado', 'Asignado', 'En progreso'] as IncidentStatus[], ...FINISHED_STATUSES],
};

/** Estados que ofrece el filtro "Estado" en una pestaña. */
export function statusesOf(view: IncidentView): IncidentStatus[] {
  return VIEW_STATUSES[view];
}

/**
 * Pestaña que contiene los resultados de unos filtros cuando la URL no indica ninguna: Finalizados
 * para "soluciones por revisar" o un estado terminal (así los enlaces del Panel abren la pestaña correcta).
 */
export function deduceView(filters: Pick<IncidentFilters, 'status' | 'pendingReview'>): IncidentView {
  const finished = filters.pendingReview || (filters.status !== 'all' && FINISHED_STATUSES.includes(filters.status));
  return finished ? 'FINISHED' : 'ACTIVE';
}

/** Cambiar de pestaña vuelve a la primera página, conserva el resto y quita un estado ajeno a ella. */
export function changeView(filters: IncidentFilters, view: IncidentView): IncidentFilters {
  const keepStatus = filters.status !== 'all' && VIEW_STATUSES[view].includes(filters.status);
  return { ...filters, view, page: 0, status: keepStatus ? filters.status : 'all' };
}

/** Etiqueta de un código de la URL; 'all' si falta o no se reconoce. */
function labelOf<T extends string>(labels: Record<string, T>, code: string | null): T | 'all' {
  return code && Object.hasOwn(labels, code) ? labels[code] : 'all';
}

export function filtersFromParams(params: ParamMap): IncidentFilters {
  const page = Number(params.get('page'));
  const status = labelOf(STATUS_LABEL, params.get('status'));
  const pendingReview = params.get('pendingReview') === 'true';
  const view = params.get('view');
  return {
    view: view && VIEWS.includes(view as IncidentView) ? (view as IncidentView) : deduceView({ status, pendingReview }),
    page: Number.isInteger(page) && page > 0 ? page : 0,
    priority: labelOf(PRIORITY_LABEL, params.get('priority')),
    status,
    q: params.get('q')?.trim() ?? '',
    pendingClassification: params.get('classification') === 'PENDING',
    unassigned: params.get('unassigned') === 'true',
    pendingReview,
    open: params.get('open') === 'true',
  };
}

/**
 * Parámetros de consulta con los nombres y códigos del backend, que son los mismos en la URL de la
 * pantalla y en GET /api/incidents. Los filtros sin aplicar no aparecen; la API recibe además `view`
 * siempre (lo añade el servicio).
 */
export function filtersToParams(filters: IncidentFilters): Params {
  const params: Params = {};
  if (filters.page > 0) params['page'] = String(filters.page);
  if (filters.priority !== 'all') params['priority'] = PRIORITY_CODE[filters.priority];
  if (filters.status !== 'all') params['status'] = STATUS_CODE[filters.status];
  if (filters.q) params['q'] = filters.q;
  if (filters.pendingClassification) params['classification'] = 'PENDING';
  if (filters.unassigned) params['unassigned'] = 'true';
  if (filters.pendingReview) params['pendingReview'] = 'true';
  if (filters.open) params['open'] = 'true';
  // La pestaña solo se escribe si no es la que se deduciría de los demás filtros.
  if (filters.view !== deduceView(filters)) params['view'] = filters.view;
  return params;
}
