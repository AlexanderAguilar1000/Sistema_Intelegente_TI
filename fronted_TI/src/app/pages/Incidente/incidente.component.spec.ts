import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, TestRequest, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { AuthService } from '../Usuarios/services/auth.service';
import { IncidenteComponent } from './incidente.component';
import { IncidentListApiResponse } from './models/incident.model';
import { toActionCards } from '../Panel/utils/summary.util';

/** RF-8: la URL guarda los filtros y cada cambio pide su página al backend. */
describe('IncidenteComponent (filtros en la URL)', () => {
  let http: HttpTestingController;
  let harness: RouterTestingHarness;

  const empty: IncidentListApiResponse = {
    incidents: [],
    empty: true,
    message: 'No hay incidentes',
    page: 0,
    size: 20,
    totalElements: 0,
    totalPages: 0,
  };

  const listRequests = (): TestRequest[] =>
    http.match((r) => r.url === '/api/incidents' && r.params.get('size') === '20');

  const open = async (url: string): Promise<void> => {
    harness = await RouterTestingHarness.create();
    await harness.navigateByUrl(url);
    harness.detectChanges();
  };

  const settle = async (): Promise<void> => {
    await harness.fixture.whenStable();
    harness.detectChanges();
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([
          { path: 'incidentes', component: IncidenteComponent },
          { path: 'mis-asignados', component: IncidenteComponent, data: { view: 'technician' } },
        ]),
      ],
    });
    TestBed.inject(AuthService).activeUser.set({ id: 1, fullName: 'Ana Sup', role: 'Supervisor' });
    http = TestBed.inject(HttpTestingController);
  });

  it('pide al backend la página y los filtros que trae la URL', async () => {
    await open('/incidentes?priority=HIGH&unassigned=true&page=1');

    const requests = listRequests();
    expect(requests.length).toBe(1);
    expect(requests[0].request.params.get('priority')).toBe('HIGH');
    expect(requests[0].request.params.get('unassigned')).toBe('true');
    expect(requests[0].request.params.get('page')).toBe('1');
  });

  it('al cambiar un filtro lo escribe en la URL y pide la primera página', async () => {
    await open('/incidentes?page=1&view=ALL');
    listRequests();
    const select = harness.routeNativeElement!.querySelector<HTMLSelectElement>(
      'select[aria-label="Filtrar por estado"]',
    )!;

    select.value = 'Resuelto';
    select.dispatchEvent(new Event('change'));
    await settle();

    expect(TestBed.inject(Router).url).toBe('/incidentes?status=RESOLVED&view=ALL');
    const requests = listRequests();
    expect(requests.length).toBe(1);
    expect(requests[0].request.params.get('status')).toBe('RESOLVED');
    expect(requests[0].request.params.get('page')).toBe('0');
  });

  it('al cambiar de página conserva los filtros, sin recalcular los indicadores', async () => {
    await open('/incidentes?priority=LOW');
    listRequests()[0].flush({ ...empty, totalElements: 41, totalPages: 3 });
    http.expectOne('/api/incidents/kpis');
    harness.detectChanges();

    harness.routeNativeElement!.querySelector<HTMLButtonElement>('button[aria-label="Página siguiente"]')!.click();
    await settle();

    expect(TestBed.inject(Router).url).toBe('/incidentes?page=1&priority=LOW');
    expect(listRequests()[0].request.params.get('page')).toBe('1');
    http.expectNone('/api/incidents/kpis');
  });

  it('sin resultados muestra el aviso', async () => {
    await open('/incidentes?q=nada');

    listRequests()[0].flush(empty);
    harness.detectChanges();

    expect(harness.routeNativeElement!.querySelector('.empty-state')?.textContent).toContain('No hay incidentes');
  });

  const cardValues = (): string[] =>
    Array.from(harness.routeNativeElement!.querySelectorAll('app-stat-card .value'), (e) => e.textContent!.trim());

  it('pinta los indicadores del backend y no cambian al pasar de página', async () => {
    await open('/incidentes');
    http.expectOne('/api/incidents/kpis').flush({
      role: 'SUPERVISOR',
      open: 12,
      openLast7Days: 3,
      inProgress: 5,
      inProgressHighPriority: 2,
      resolvedThisMonth: 8,
      pendingClassification: 1,
    });
    listRequests()[0].flush({ ...empty, totalElements: 41, totalPages: 3 });
    harness.detectChanges();
    expect(cardValues()).toEqual(['12', '05', '08', '01']);

    harness.routeNativeElement!.querySelector<HTMLButtonElement>('button[aria-label="Página siguiente"]')!.click();
    await settle();
    listRequests()[0].flush({ ...empty, page: 1, totalElements: 41, totalPages: 3 });
    harness.detectChanges();

    expect(cardValues()).toEqual(['12', '05', '08', '01']);
    http.expectNone('/api/incidents/kpis');
  });

  it('en Mis asignados pinta los indicadores del técnico', async () => {
    TestBed.inject(AuthService).activeUser.set({ id: 2, fullName: 'Luis Tec', role: 'Técnico' });
    await open('/mis-asignados');

    http.expectOne('/api/incidents/kpis').flush({ role: 'TECHNICIAN', toStart: 2, inProgress: 3, resolvedThisMonth: 4 });
    harness.detectChanges();

    expect(cardValues()).toEqual(['02', '03', '04']);
  });

  const tab = (label: string): HTMLButtonElement =>
    Array.from(harness.routeNativeElement!.querySelectorAll<HTMLButtonElement>('[role="tab"]')).find(
      (t) => t.textContent?.trim() === label,
    )!;

  it('al entrar abre Activos y lo pide al backend aunque la URL no lo diga', async () => {
    await open('/incidentes');

    expect(listRequests()[0].request.params.get('view')).toBe('ACTIVE');
    expect(tab('Activos').getAttribute('aria-selected')).toBe('true');
  });

  it('al cambiar de pestaña refleja la vista en la URL y vuelve a la primera página', async () => {
    await open('/incidentes?page=1&q=correo&priority=HIGH');
    listRequests();

    tab('Finalizados').click();
    await settle();

    expect(TestBed.inject(Router).url).toBe('/incidentes?priority=HIGH&q=correo&view=FINISHED');
    const request = listRequests()[0].request;
    expect(request.params.get('view')).toBe('FINISHED');
    expect(request.params.get('page')).toBe('0');
    expect(request.params.get('q')).toBe('correo');
    expect(request.params.get('priority')).toBe('HIGH');
  });

  it('cambiar a otra pestaña quita un estado ajeno a ella', async () => {
    await open('/incidentes?status=IN_PROGRESS');
    listRequests();

    tab('Finalizados').click();
    await settle();

    const request = listRequests()[0].request;
    expect(request.params.get('view')).toBe('FINISHED');
    expect(request.params.has('status')).toBeFalse();
  });

  it('un enlace "soluciones por revisar" abre Finalizados', async () => {
    await open('/incidentes?pendingReview=true');

    expect(listRequests()[0].request.params.get('view')).toBe('FINISHED');
    expect(tab('Finalizados').getAttribute('aria-selected')).toBe('true');
  });

  it('"Limpiar filtros" vuelve a Activos', async () => {
    await open('/incidentes?view=ALL&priority=LOW');
    listRequests();

    harness.routeNativeElement!.querySelector<HTMLButtonElement>('button[aria-label="Limpiar filtros"]')!.click();
    await settle();

    expect(TestBed.inject(Router).url).toBe('/incidentes');
    expect(listRequests()[0].request.params.get('view')).toBe('ACTIVE');
  });

  it('Mis asignados también muestra las tres pestañas', async () => {
    TestBed.inject(AuthService).activeUser.set({ id: 2, fullName: 'Luis Tec', role: 'Técnico' });
    await open('/mis-asignados');

    expect(harness.routeNativeElement!.querySelectorAll('[role="tab"]').length).toBe(3);
    expect(tab('Activos').getAttribute('aria-selected')).toBe('true');
  });

  /** RF-8, RF-16: cada tarjeta del Panel abre la pestaña que contiene lo que cuenta. */
  describe('enlaces del Panel', () => {
    const counts = { unassigned: 4, highPriorityOpen: 2, pendingClassification: 1, pendingReview: 3 };
    const cases: [string, string, string, Record<string, string>][] = [
      ['Sin asignar', 'Activos', 'ACTIVE', { unassigned: 'true' }],
      ['Alta prioridad', 'Activos', 'ACTIVE', { priority: 'HIGH', open: 'true' }],
      ['Pendientes de clasificación', 'Activos', 'ACTIVE', { classification: 'PENDING' }],
      ['Soluciones por revisar', 'Finalizados', 'FINISHED', { pendingReview: 'true' }],
    ];

    cases.forEach(([label, tabLabel, view, expected], i) => {
      it(`"${label}" abre ${tabLabel} con su filtro y muestra tantos incidentes como cuenta`, async () => {
        const card = toActionCards(counts)[i];
        expect(card.label).toBe(label);
        const total = Object.values(counts)[i];

        await open(TestBed.inject(Router).serializeUrl(TestBed.inject(Router).createUrlTree(['/incidentes'], { queryParams: card.queryParams })));

        const request = listRequests()[0];
        expect(request.request.params.get('view')).toBe(view);
        for (const [key, value] of Object.entries(expected)) {
          expect(request.request.params.get(key)).toBe(value);
        }
        request.flush({ ...empty, empty: false, message: null, totalElements: total, totalPages: 1 });
        harness.detectChanges();

        expect(tab(tabLabel).getAttribute('aria-selected')).toBe('true');
        expect(harness.routeNativeElement!.querySelector('.count')?.textContent?.trim()).toBe(String(total));
      });
    });
  });
});
