import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, TestRequest, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { AuthService } from '../Usuarios/services/auth.service';
import { IncidentSummaryApiResponse } from './models/summary.model';
import { PanelComponent } from './panel.component';

@Component({ template: '' })
class BlankComponent {}

/** RF-16: el Panel del supervisor pinta el resumen del backend, con sus estados y enlaces. */
describe('PanelComponent', () => {
  let http: HttpTestingController;
  let harness: RouterTestingHarness;

  const summary: IncidentSummaryApiResponse = {
    generatedAt: '2026-12-14T10:00:00Z',
    actionCounts: { unassigned: 4, highPriorityOpen: 2, pendingClassification: 1, pendingReview: 1 },
    attention: {
      total: 7,
      items: [
        { id: 42, code: 'INC-2026-0042', title: 'Reporte no carga', priority: 'HIGH', reason: 'UNASSIGNED', waitingHours: 5 },
        { id: 39, code: 'INC-2026-0039', title: 'VPN caída', priority: 'HIGH', reason: 'NOT_STARTED', waitingHours: 3 },
        { id: 44, code: 'INC-2026-0044', title: 'Impresora', priority: null, reason: 'PENDING_CLASSIFICATION', waitingHours: 1 },
      ],
    },
    technicianLoad: [
      { technicianId: 7, fullName: 'Marta Ruiz', area: 'APPLICATIONS', activeIncidents: 2 },
      { technicianId: 8, fullName: 'Luis Pérez', area: 'DATABASE', activeIncidents: 4 },
      { technicianId: 9, fullName: 'Sofía Gil', area: 'SECURITY', activeIncidents: 0 },
    ],
    priorityDistribution: { HIGH: 2, MEDIUM: 5, LOW: 3 },
  };

  const calm: IncidentSummaryApiResponse = {
    ...summary,
    attention: { total: 0, items: [] },
    technicianLoad: [],
    priorityDistribution: { HIGH: 0, MEDIUM: 0, LOW: 0 },
  };

  const host = (): HTMLElement => harness.routeNativeElement!;
  const text = (selector: string): string[] =>
    Array.from(host().querySelectorAll(selector), (e) => e.textContent!.replace(/\s+/g, ' ').trim());
  const requests = (): TestRequest[] => http.match('/api/incidents/summary');

  const open = async (): Promise<void> => {
    harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/panel');
    harness.detectChanges();
  };

  const settle = async (): Promise<void> => {
    await harness.fixture.whenStable();
    harness.detectChanges();
  };

  /** Abre el Panel y responde al resumen con `body`. */
  const openWith = async (body: IncidentSummaryApiResponse): Promise<void> => {
    await open();
    requests()[0].flush(body);
    harness.detectChanges();
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([
          { path: 'panel', component: PanelComponent },
          { path: 'incidentes', component: BlankComponent },
          { path: 'incidentes/:id', component: BlankComponent },
        ]),
      ],
    });
    TestBed.inject(AuthService).activeUser.set({ id: 1, fullName: 'Ana Sup', role: 'Supervisor' });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('pide el resumen al backend y mientras llega muestra el estado de carga', async () => {
    await open();

    expect(requests().length).toBe(1);
    expect(host().querySelector('[aria-busy="true"]')).not.toBeNull();
    expect(host().querySelector('.action-link')).toBeNull();
  });

  it('no pide el resumen si el usuario activo no es supervisor', async () => {
    TestBed.inject(AuthService).activeUser.set({ id: 2, fullName: 'Luis Tec', role: 'Técnico' });

    await open();

    http.expectNone('/api/incidents/summary');
  });

  it('pinta las cuatro tarjetas de acción con los valores del backend', async () => {
    await openWith(summary);

    expect(host().querySelector('[aria-busy="true"]')).toBeNull();
    expect(text('.action-link app-stat-card')).toEqual([
      jasmine.stringContaining('Sin asignar'),
      jasmine.stringContaining('Alta prioridad'),
      jasmine.stringContaining('Pendientes de clasificación'),
      jasmine.stringContaining('Soluciones por revisar'),
    ]);
    expect(text('.action-link .value')).toEqual(['04', '02', '01', '01']);
  });

  it('cada tarjeta abre el listado de Incidentes con su filtro', async () => {
    await openWith(summary);

    const hrefs = Array.from(host().querySelectorAll<HTMLAnchorElement>('.action-link'), (a) => a.getAttribute('href'));
    expect(hrefs).toEqual([
      '/incidentes?unassigned=true',
      '/incidentes?priority=HIGH&open=true',
      '/incidentes?classification=PENDING',
      '/incidentes?pendingReview=true',
    ]);
    // "Soluciones por revisar" solo tiene resultados en Finalizados: el listado la deduce de este enlace.
    expect(hrefs[3]).not.toContain('view=ACTIVE');

    host().querySelectorAll<HTMLAnchorElement>('.action-link')[1].click();
    await settle();

    expect(TestBed.inject(Router).url).toBe('/incidentes?priority=HIGH&open=true');
  });

  it('"Requiere atención" muestra prioridad, código, título y motivo de cada alerta', async () => {
    await openWith(summary);

    const rows = text('.attention-list li');
    expect(rows.length).toBe(3);
    expect(rows[0]).toContain('Alta');
    expect(rows[0]).toContain('INC-2026-0042');
    expect(rows[0]).toContain('Reporte no carga');
    expect(rows[0]).toContain('Sin asignar · 5 h');
    expect(rows[1]).toContain('Sin iniciar · 3 h');
    expect(rows[2]).toContain('Sin clasificar');
    expect(text('.attention-total')).toEqual(['Mostrando 3 de 7 alertas']);
  });

  it('al pulsar una alerta abre el detalle de ese incidente', async () => {
    await openWith(summary);

    host().querySelectorAll<HTMLAnchorElement>('.attention-list a')[1].click();
    await settle();

    expect(TestBed.inject(Router).url).toBe('/incidentes/39');
  });

  it('sin alertas muestra "Todo al día"', async () => {
    await openWith(calm);

    expect(text('.attention-empty')).toEqual([jasmine.stringContaining('Todo al día')]);
    expect(host().querySelector('.attention-list')).toBeNull();
  });

  it('dibuja la carga por técnico con barras en CSS, incluido quien tiene 0', async () => {
    await openWith(summary);

    const rows = text('.load-row');
    expect(rows.length).toBe(3);
    expect(rows[0]).toContain('Marta Ruiz');
    expect(rows[0]).toContain('Aplicaciones');
    expect(rows[1]).toContain('Luis Pérez');
    expect(rows[2]).toContain('Sofía Gil');
    expect(text('.load-row .bar-count')).toEqual(['2', '4', '0']);
    const widths = Array.from(host().querySelectorAll<HTMLElement>('.load-row .bar-fill'), (e) => e.style.width);
    expect(widths).toEqual(['50%', '100%', '0%']);
  });

  it('dibuja la distribución por prioridad de los abiertos', async () => {
    await openWith(summary);

    expect(text('.priority-row .bar-label')).toEqual(['Alta', 'Media', 'Baja']);
    expect(text('.priority-row .bar-count')).toEqual(['2', '5', '3']);
    const widths = Array.from(host().querySelectorAll<HTMLElement>('.priority-row .bar-fill'), (e) => e.style.width);
    expect(widths).toEqual(['40%', '100%', '60%']);
  });

  it('sin técnicos registrados lo dice en lugar de dejar el bloque vacío', async () => {
    await openWith(calm);

    expect(text('.load-empty')).toEqual([jasmine.stringContaining('No hay técnicos')]);
  });

  it('si falla muestra el error y "Reintentar" vuelve a pedir el resumen', async () => {
    await open();
    requests()[0].flush({}, { status: 500, statusText: 'Error' });
    harness.detectChanges();

    expect(text('.panel-error')).toEqual([jasmine.stringContaining('No se pudo cargar el Panel.')]);
    expect(host().querySelector('.action-link')).toBeNull();

    host().querySelector<HTMLButtonElement>('.panel-error button')!.click();
    harness.detectChanges();
    const retry = requests();
    expect(retry.length).toBe(1);
    retry[0].flush(summary);
    harness.detectChanges();

    expect(host().querySelector('.panel-error')).toBeNull();
    expect(text('.action-link .value')).toEqual(['04', '02', '01', '01']);
  });
});
