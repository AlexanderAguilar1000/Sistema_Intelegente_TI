import { IncidentStatus, Priority } from '../models/incident.model';

export const PRIORITIES: Priority[] = ['Alta', 'Media', 'Baja'];
export const STATUSES: IncidentStatus[] = ['Registrado', 'Asignado', 'En progreso', 'Resuelto', 'Cerrado sin solución'];

export const pad2 = (n: number): string => String(n).padStart(2, '0');

/** "Octubre 2026" para el mes en curso. */
export function currentPeriod(now: Date = new Date()): string {
  const month = now.toLocaleDateString('es', { month: 'long' });
  return `${month} ${now.getFullYear()}`;
}
