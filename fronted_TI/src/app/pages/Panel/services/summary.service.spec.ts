import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { IncidentSummaryApiResponse } from '../models/summary.model';
import { SummaryService } from './summary.service';

/** RF-16: el servicio pide el resumen al backend y no calcula nada. */
describe('SummaryService', () => {
  let service: SummaryService;
  let http: HttpTestingController;

  const summary: IncidentSummaryApiResponse = {
    generatedAt: '2026-12-14T10:00:00Z',
    actionCounts: { unassigned: 4, highPriorityOpen: 2, pendingClassification: 1, pendingReview: 1 },
    attention: { total: 0, items: [] },
    technicianLoad: [],
    priorityDistribution: { HIGH: 2, MEDIUM: 5, LOW: 3 },
  };

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(SummaryService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('pide GET /api/incidents/summary y guarda lo recibido', () => {
    service.loadSummary();

    expect(service.loading()).toBeTrue();
    expect(service.summary()).toBeNull();
    http.expectOne('/api/incidents/summary').flush(summary);

    expect(service.loading()).toBeFalse();
    expect(service.summary()).toEqual(summary);
    expect(service.error()).toBeNull();
  });

  it('si falla deja un mensaje y ningún dato', () => {
    service.loadSummary();
    http.expectOne('/api/incidents/summary').flush({}, { status: 500, statusText: 'Error' });

    expect(service.loading()).toBeFalse();
    expect(service.summary()).toBeNull();
    expect(service.error()).toBe('No se pudo cargar el Panel.');
  });

  it('al reintentar limpia el error y vuelve a pedirlo', () => {
    service.loadSummary();
    http.expectOne('/api/incidents/summary').flush({}, { status: 500, statusText: 'Error' });

    service.loadSummary();

    expect(service.error()).toBeNull();
    expect(service.loading()).toBeTrue();
    http.expectOne('/api/incidents/summary').flush(summary);
    expect(service.summary()).toEqual(summary);
  });

  it('una petición nueva cancela la anterior para que no llegue un resumen atrasado', () => {
    service.loadSummary();
    const first = http.expectOne('/api/incidents/summary');
    service.loadSummary();

    expect(first.cancelled).toBeTrue();
    http.expectOne('/api/incidents/summary').flush(summary);
  });
});
