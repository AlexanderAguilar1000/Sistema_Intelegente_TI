import { IncidentKpi, IncidentKpisApiResponse } from '../models/incident.model';
import { pad2 } from './incident.util';

type Values = Partial<Record<string, number>>;

interface Card extends Pick<IncidentKpi, 'label' | 'icon' | 'tone'> {
  field: string;
  helper: (values: Values) => string;
}

const CARDS: Record<IncidentKpisApiResponse['role'], Card[]> = {
  SUPERVISOR: [
    { field: 'open', label: 'Incidentes abiertos', helper: (v) => `+${v['openLast7Days']} en los últimos 7 días`, icon: 'clipboard-list', tone: 'blue' },
    { field: 'inProgress', label: 'En progreso', helper: (v) => `${v['inProgressHighPriority']} de prioridad alta`, icon: 'activity', tone: 'amber' },
    { field: 'resolvedThisMonth', label: 'Resueltos este mes', helper: () => 'Del mes en curso', icon: 'shield-check', tone: 'green' },
    { field: 'pendingClassification', label: 'Pendientes de clasificación', helper: () => 'Requieren revisión', icon: 'alert-circle', tone: 'red' },
  ],
  TECHNICIAN: [
    { field: 'toStart', label: 'Por iniciar', helper: () => 'Asignados a ti', icon: 'user-check', tone: 'blue' },
    { field: 'inProgress', label: 'En progreso', helper: () => 'Trabajo activo', icon: 'activity', tone: 'amber' },
    { field: 'resolvedThisMonth', label: 'Resueltos este mes', helper: () => 'Del mes en curso', icon: 'shield-check', tone: 'green' },
  ],
};

/**
 * Tarjetas de una vista a partir de lo que calcula el backend (RF-15). Mientras no haya datos de ese
 * rol (cargando o con error) muestra "—" en lugar de un cero que parecería real.
 */
export function toKpiCards(role: IncidentKpisApiResponse['role'], kpis: IncidentKpisApiResponse | null): IncidentKpi[] {
  const values = kpis?.role === role ? (kpis as unknown as Values) : null;
  return CARDS[role].map(({ field, helper, label, icon, tone }) => ({
    label,
    icon,
    tone,
    value: values ? pad2(values[field]!) : '—',
    helper: values ? helper(values) : 'Sin datos',
  }));
}
