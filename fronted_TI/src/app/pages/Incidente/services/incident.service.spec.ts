import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, TestRequest, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { IncidentApiResponse, IncidentKpisApiResponse, IncidentListApiResponse } from '../models/incident.model';
import { DEFAULT_FILTERS } from '../utils/incident-filters.util';
import { IncidentService } from './incident.service';

/** RF-8: el listado se pide paginado al backend. */
describe('IncidentService (listado paginado)', () => {
  let service: IncidentService;
  let http: HttpTestingController;

  const dto: IncidentApiResponse = {
    id: 7,
    title: 'Reporte no carga',
    description: 'Error 500',
    status: 'REGISTERED',
    classificationStatus: 'PENDING',
    type: null,
    priority: null,
    area: null,
    createdBy: 1,
    assignedTo: null,
    assignedToName: null,
    createdAt: '2026-11-20T10:00:00Z',
  };

  const pageOf = (overrides: Partial<IncidentListApiResponse> = {}): IncidentListApiResponse => ({
    incidents: [dto],
    empty: false,
    message: null,
    page: 0,
    size: 20,
    totalElements: 41,
    totalPages: 3,
    ...overrides,
  });

  const expectList = (size: string): TestRequest =>
    http.expectOne((r) => r.method === 'GET' && r.url === '/api/incidents' && r.params.get('size') === size);

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(IncidentService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('pide la primera página de 20 sin filtro y guarda los totales', () => {
    service.loadIncidents();

    const request = expectList('20');
    expect(request.request.params.get('page')).toBe('0');
    expect(request.request.params.has('priority')).toBeFalse();
    expect(request.request.params.get('view')).toBe('ACTIVE');
    request.flush(pageOf());

    expect(service.incidents().map((i) => i.id)).toEqual([7]);
    expect(service.page()).toBe(0);
    expect(service.totalElements()).toBe(41);
    expect(service.totalPages()).toBe(3);
    expect(service.loading()).toBeFalse();
  });

  it('envía la página y la prioridad como parámetros de consulta', () => {
    service.loadIncidents({ ...DEFAULT_FILTERS, page: 2, priority: 'Alta' });

    const request = expectList('20');
    expect(request.request.params.get('page')).toBe('2');
    expect(request.request.params.get('priority')).toBe('HIGH');
    request.flush(pageOf({ page: 2 }));

    expect(service.page()).toBe(2);
    expect(service.filters().priority).toBe('Alta');
  });

  it('envía al backend el estado, la búsqueda y los filtros del Panel', () => {
    service.loadIncidents({
      ...DEFAULT_FILTERS,
      status: 'Resuelto',
      q: 'correo',
      pendingClassification: true,
      unassigned: true,
      pendingReview: true,
    });

    const request = expectList('20');
    const { params } = request.request;
    expect(params.get('status')).toBe('RESOLVED');
    expect(params.get('q')).toBe('correo');
    expect(params.get('classification')).toBe('PENDING');
    expect(params.get('unassigned')).toBe('true');
    expect(params.get('pendingReview')).toBe('true');
    request.flush(pageOf());
  });

  it('cancela la petición anterior si se pide otra página antes de que responda', () => {
    service.loadIncidents();
    const first = expectList('20');

    service.loadIncidents({ ...DEFAULT_FILTERS, page: 1 });

    expect(first.cancelled).toBeTrue();
    expectList('20').flush(pageOf({ page: 1 }));
    expect(service.page()).toBe(1);
  });

  const kpis: IncidentKpisApiResponse = { role: 'TECHNICIAN', toStart: 2, inProgress: 3, resolvedThisMonth: 4 };

  const expectKpis = (): TestRequest => http.expectOne('/api/incidents/kpis');

  it('pide los indicadores al backend sin tocar el listado', () => {
    service.loadKpis();
    expectKpis().flush(kpis);

    expect(service.kpis()).toEqual(kpis);
    expect(service.incidents()).toEqual([]);
  });

  it('si fallan los indicadores no conserva los anteriores', () => {
    service.loadKpis();
    expectKpis().flush(kpis);

    service.loadKpis();
    expect(service.kpis()).toBeNull();
    expectKpis().flush('error', { status: 500, statusText: 'Server Error' });

    expect(service.kpis()).toBeNull();
  });

  it('al registrar un incidente recarga la primera página y los indicadores', () => {
    service.loadIncidents({ ...DEFAULT_FILTERS, page: 2, priority: 'Baja' });
    expectList('20').flush(pageOf({ page: 2 }));

    service.createIncident({ title: 'Nuevo', description: 'Detalle' }).subscribe();
    http.expectOne((r) => r.method === 'POST' && r.url === '/api/incidents').flush(dto);

    const list = expectList('20');
    expect(list.request.params.get('page')).toBe('0');
    expect(list.request.params.get('priority')).toBe('LOW');
    list.flush(pageOf());
    expectKpis().flush(kpis);
  });
});
