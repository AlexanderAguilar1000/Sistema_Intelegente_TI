import { Params } from '@angular/router';
import { IncidentKpi, Priority } from '../../Incidente/models/incident.model';
import { PRIORITY_LABEL } from '../../Incidente/utils/incident-api.util';
import { pad2 } from '../../Incidente/utils/incident.util';
import { DEFAULT_FILTERS, IncidentFilters, deduceView, filtersToParams } from '../../Incidente/utils/incident-filters.util';
import { ActionCountsApiResponse, AttentionItemApiResponse } from '../models/summary.model';

/** Tarjeta de acción: un indicador y el filtro con el que abre el listado de Incidentes. */
export interface ActionCard extends IncidentKpi {
  queryParams: Params;
}

interface CardDefinition extends Pick<IncidentKpi, 'label' | 'icon' | 'tone'> {
  field: keyof ActionCountsApiResponse;
  filters: Partial<IncidentFilters>;
}

/** El filtro de cada tarjeta se escribe con los mismos códigos que lee el listado desde la URL. */
const CARDS: CardDefinition[] = [
  { field: 'unassigned', label: 'Sin asignar', icon: 'clipboard-list', tone: 'blue', filters: { unassigned: true } },
  { field: 'highPriorityOpen', label: 'Alta prioridad', icon: 'alert-circle', tone: 'red', filters: { priority: 'Alta', open: true } },
  { field: 'pendingClassification', label: 'Pendientes de clasificación', icon: 'activity', tone: 'amber', filters: { pendingClassification: true } },
  { field: 'pendingReview', label: 'Soluciones por revisar', icon: 'shield-check', tone: 'green', filters: { pendingReview: true } },
];

/** Parámetros del enlace: la pestaña que contiene los resultados del filtro (Soluciones por revisar → Finalizados). */
function linkParams(filters: Partial<IncidentFilters>): Params {
  const full = { ...DEFAULT_FILTERS, ...filters };
  return filtersToParams({ ...full, view: deduceView(full) });
}

/** Tarjetas del Panel (RF-16). Sin datos muestra "—" en lugar de un cero que parecería real. */
export function toActionCards(counts: ActionCountsApiResponse | null): ActionCard[] {
  return CARDS.map(({ field, label, icon, tone, filters }) => ({
    label,
    icon,
    tone,
    value: counts ? pad2(counts[field]) : '—',
    helper: counts ? 'Ver lista' : 'Sin datos',
    queryParams: linkParams(filters),
  }));
}

/** "Sin asignar · 5 h": el motivo de la alerta con sus horas de espera, que calcula el backend. */
export function attentionText(item: AttentionItemApiResponse): string {
  switch (item.reason) {
    case 'PENDING_CLASSIFICATION':
      return 'Sin clasificar';
    case 'UNASSIGNED':
      return `Sin asignar · ${item.waitingHours} h`;
    case 'NOT_STARTED':
      return `Sin iniciar · ${item.waitingHours} h`;
  }
}

/** Ancho de cada barra en %: el valor mayor ocupa todo el ancho. Es solo escala visual. */
export function barWidths(values: number[]): number[] {
  const max = Math.max(0, ...values);
  return values.map((value) => (max > 0 ? Math.round((value / max) * 100) : 0));
}

export interface Bar {
  label: string;
  value: number;
  /** Porcentaje del ancho disponible. */
  width: number;
}

const PRIORITY_ORDER: Priority[] = ['Alta', 'Media', 'Baja'];

/** Barras Alta, Media y Baja a partir de la distribución por código del backend. */
export function toPriorityBars(distribution: Record<string, number>): Bar[] {
  const values = PRIORITY_ORDER.map((label) => {
    const code = Object.keys(PRIORITY_LABEL).find((c) => PRIORITY_LABEL[c] === label)!;
    return distribution[code] ?? 0;
  });
  const widths = barWidths(values);
  return PRIORITY_ORDER.map((label, i) => ({ label, value: values[i], width: widths[i] }));
}
