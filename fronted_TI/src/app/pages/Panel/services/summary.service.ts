import { HttpClient } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { Subscription } from 'rxjs';
import { IncidentSummaryApiResponse } from '../models/summary.model';

@Injectable({ providedIn: 'root' })
export class SummaryService {
  private http = inject(HttpClient);

  /** Resumen del Panel; nulo mientras se carga o si falla. */
  readonly summary = signal<IncidentSummaryApiResponse | null>(null);
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);

  private request?: Subscription;

  /** GET /api/incidents/summary (RF-16): solo supervisor. Una petición nueva cancela la anterior. */
  loadSummary(): void {
    this.request?.unsubscribe();
    this.summary.set(null);
    this.error.set(null);
    this.loading.set(true);
    this.request = this.http.get<IncidentSummaryApiResponse>('/api/incidents/summary').subscribe({
      next: (res) => {
        this.summary.set(res);
        this.loading.set(false);
      },
      error: () => {
        this.error.set('No se pudo cargar el Panel.');
        this.loading.set(false);
      },
    });
  }
}
