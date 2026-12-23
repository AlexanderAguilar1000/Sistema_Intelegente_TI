import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { Observable, Subscription, map, tap } from 'rxjs';
import {
  ClassificationValues,
  ClassifyIncidentBody,
  ClosureReason,
  Incident,
  IncidentAnalysis,
  IncidentApiResponse,
  IncidentDetail,
  IncidentDetailApiResponse,
  IncidentKpisApiResponse,
  IncidentListApiResponse,
} from '../models/incident.model';
import { AREA_CODE, PRIORITY_CODE, TYPE_CODE, toIncident, toIncidentDetail } from '../utils/incident-api.util';
import { DEFAULT_FILTERS, IncidentFilters, filtersToParams } from '../utils/incident-filters.util';

const PAGE_SIZE = 20;

@Injectable({ providedIn: 'root' })
export class IncidentService {
  private http = inject(HttpClient);

  /** Incidentes de la página visible. */
  readonly incidents = signal<Incident[]>([]);
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);
  /** Página visible (empieza en 0) y totales de todas las páginas, tal como los da el backend. */
  readonly page = signal(0);
  readonly totalPages = signal(0);
  readonly totalElements = signal(0);
  /** Filtros de la última petición del listado. */
  readonly filters = signal<IncidentFilters>(DEFAULT_FILTERS);
  /** Indicadores de volumen; nulo mientras se cargan o si fallan. */
  readonly kpis = signal<IncidentKpisApiResponse | null>(null);

  private listRequest?: Subscription;
  private kpiRequest?: Subscription;

  /** POST /api/incidents: registra el incidente; el backend lo clasifica con IA. */
  createIncident(body: { title: string; description: string }): Observable<Incident> {
    return this.http.post<IncidentApiResponse>('/api/incidents', body).pipe(
      map(toIncident),
      // El incidente nuevo es el más reciente: se vuelve a pedir la primera página.
      tap(() => {
        this.loadIncidents({ ...this.filters(), page: 0 });
        this.loadKpis();
      }),
    );
  }

  /**
   * GET /api/incidents: el backend filtra, ordena por creación descendente y pagina. Una petición
   * nueva cancela la anterior para que no llegue una página atrasada.
   */
  loadIncidents(filters: IncidentFilters = DEFAULT_FILTERS): void {
    this.listRequest?.unsubscribe();
    this.loading.set(true);
    this.error.set(null);
    this.page.set(filters.page);
    this.filters.set(filters);

    const params = new HttpParams({
      fromObject: { ...filtersToParams(filters), view: filters.view, page: filters.page, size: PAGE_SIZE },
    });

    this.listRequest = this.http.get<IncidentListApiResponse>('/api/incidents', { params }).subscribe({
      next: (res) => {
        this.incidents.set(res.incidents.map(toIncident));
        this.page.set(res.page);
        this.totalPages.set(res.totalPages);
        this.totalElements.set(res.totalElements);
        this.loading.set(false);
      },
      error: () => {
        this.error.set('No se pudo cargar la lista de incidentes.');
        this.loading.set(false);
      },
    });
  }

  /** GET /api/incidents/kpis: el backend los calcula sobre todo lo que ve el usuario activo. */
  loadKpis(): void {
    this.kpiRequest?.unsubscribe();
    this.kpis.set(null);
    this.kpiRequest = this.http.get<IncidentKpisApiResponse>('/api/incidents/kpis').subscribe({
      next: (res) => this.kpis.set(res),
      error: () => this.kpis.set(null),
    });
  }

  /** GET /api/incidents/{id}: 404 si no existe, 403 si el técnico no es el asignado. */
  getDetail(id: number): Observable<IncidentDetail> {
    return this.http.get<IncidentDetailApiResponse>(`/api/incidents/${id}`).pipe(map(toIncidentDetail));
  }

  /** PUT /api/incidents/{id}/assignment: solo supervisor. Devuelve el detalle actualizado (estado Asignado). */
  assignIncident(id: number, technicianId: number, technicianName: string): Observable<IncidentDetail> {
    return this.http.put<IncidentDetailApiResponse>(`/api/incidents/${id}/assignment`, { technicianId }).pipe(
      map(toIncidentDetail),
      tap((detail) =>
        this.incidents.update((list) =>
          list.map((i) => (i.id === id ? { ...i, status: detail.status, assignedToName: technicianName } : i)),
        ),
      ),
    );
  }

  /** POST /api/incidents/{id}/start: solo el técnico asignado. Devuelve el detalle actualizado (estado En progreso). */
  startIncident(id: number): Observable<IncidentDetail> {
    return this.http.post<IncidentDetailApiResponse>(`/api/incidents/${id}/start`, {}).pipe(
      map(toIncidentDetail),
      tap((detail) =>
        this.incidents.update((list) => list.map((i) => (i.id === id ? { ...i, status: detail.status } : i))),
      ),
    );
  }

  /** POST /api/incidents/{id}/resolution: solo el técnico asignado. Devuelve el detalle actualizado (estado Resuelto). */
  resolveIncident(id: number, solution: string): Observable<IncidentDetail> {
    return this.http.post<IncidentDetailApiResponse>(`/api/incidents/${id}/resolution`, { solution }).pipe(
      map(toIncidentDetail),
      tap((detail) =>
        this.incidents.update((list) => list.map((i) => (i.id === id ? { ...i, status: detail.status } : i))),
      ),
    );
  }

  /** POST /api/incidents/{id}/closure: solo el técnico asignado. Devuelve el detalle actualizado (Cerrado sin solución). */
  closeWithoutSolution(id: number, reason: ClosureReason): Observable<IncidentDetail> {
    return this.http.post<IncidentDetailApiResponse>(`/api/incidents/${id}/closure`, { reason }).pipe(
      map(toIncidentDetail),
      tap((detail) =>
        this.incidents.update((list) => list.map((i) => (i.id === id ? { ...i, status: detail.status } : i))),
      ),
    );
  }

  /** POST /api/incidents/{id}/solution/approval: solo supervisor. Si la IA falla el detalle vuelve aún pendiente. */
  approveSolution(id: number): Observable<IncidentDetail> {
    return this.http.post<IncidentDetailApiResponse>(`/api/incidents/${id}/solution/approval`, {}).pipe(map(toIncidentDetail));
  }

  /** POST /api/incidents/{id}/solution/rejection: solo supervisor. La solución no se indexa nunca. */
  rejectSolution(id: number): Observable<IncidentDetail> {
    return this.http.post<IncidentDetailApiResponse>(`/api/incidents/${id}/solution/rejection`, {}).pipe(map(toIncidentDetail));
  }

  /** POST /api/incidents/{id}/analysis: pasos de diagnóstico y casos similares generados por IA. */
  analyzeIncident(id: number): Observable<IncidentAnalysis> {
    return this.http.post<IncidentAnalysis>(`/api/incidents/${id}/analysis`, {});
  }

  /** POST /api/incidents/{id}/classification/retry: reintenta la clasificación con IA. Devuelve el detalle actualizado. */
  retryClassification(id: number): Observable<IncidentDetail> {
    return this.http.post<IncidentDetailApiResponse>(`/api/incidents/${id}/classification/retry`, {}).pipe(
      map(toIncidentDetail),
      tap((detail) =>
        this.incidents.update((list) =>
          list.map((i) =>
            i.id === id
              ? {
                  ...i,
                  status: detail.status,
                  type: detail.type,
                  priority: detail.priority,
                  area: detail.area,
                  pendingClassification: detail.pendingClassification,
                }
              : i,
          ),
        ),
      ),
    );
  }

  /** PATCH /api/incidents/{id}/classification: solo supervisor. Devuelve el detalle ya actualizado. */
  correctClassification(id: number, values: ClassificationValues): Observable<IncidentDetail> {
    const body: ClassifyIncidentBody = {
      type: TYPE_CODE[values.type],
      priority: PRIORITY_CODE[values.priority],
      area: AREA_CODE[values.area],
    };
    return this.http.patch<IncidentDetailApiResponse>(`/api/incidents/${id}/classification`, body).pipe(
      map(toIncidentDetail),
      // Mantiene el listado en sincronía (clasificación y, si el área excluyó al técnico, estado/asignación).
      tap((detail) =>
        this.incidents.update((list) =>
          list.map((i) =>
            i.id === id
              ? {
                  ...i,
                  status: detail.status,
                  type: detail.type,
                  priority: detail.priority,
                  area: detail.area,
                  pendingClassification: detail.pendingClassification,
                  assignedToName: detail.assignedTo ? i.assignedToName : undefined,
                }
              : i,
          ),
        ),
      ),
    );
  }
}
