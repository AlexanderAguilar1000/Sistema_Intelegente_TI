import { SupervisorKpisApiResponse, TechnicianKpisApiResponse } from '../models/incident.model';
import { toKpiCards } from './incident-kpi.util';

/** RF-15: las tarjetas pintan lo que calcula el backend, sin recalcular nada. */
describe('toKpiCards', () => {
  const supervisor: SupervisorKpisApiResponse = {
    role: 'SUPERVISOR',
    open: 120,
    openLast7Days: 3,
    inProgress: 5,
    inProgressHighPriority: 2,
    resolvedThisMonth: 8,
    pendingClassification: 0,
  };
  const technician: TechnicianKpisApiResponse = {
    role: 'TECHNICIAN',
    toStart: 2,
    inProgress: 3,
    resolvedThisMonth: 4,
  };

  const summary = (cards: ReturnType<typeof toKpiCards>) => cards.map((c) => [c.label, c.value, c.helper]);

  it('muestra los cuatro indicadores del supervisor con los valores recibidos', () => {
    expect(summary(toKpiCards('SUPERVISOR', supervisor))).toEqual([
      ['Incidentes abiertos', '120', '+3 en los últimos 7 días'],
      ['En progreso', '05', '2 de prioridad alta'],
      ['Resueltos este mes', '08', 'Del mes en curso'],
      ['Pendientes de clasificación', '00', 'Requieren revisión'],
    ]);
  });

  it('muestra los tres indicadores del técnico', () => {
    expect(summary(toKpiCards('TECHNICIAN', technician))).toEqual([
      ['Por iniciar', '02', 'Asignados a ti'],
      ['En progreso', '03', 'Trabajo activo'],
      ['Resueltos este mes', '04', 'Del mes en curso'],
    ]);
  });

  it('sin datos, o con los de la otra vista, no inventa ceros', () => {
    expect(toKpiCards('SUPERVISOR', null).map((c) => c.value)).toEqual(['—', '—', '—', '—']);
    expect(toKpiCards('TECHNICIAN', supervisor).map((c) => c.value)).toEqual(['—', '—', '—']);
  });
});
