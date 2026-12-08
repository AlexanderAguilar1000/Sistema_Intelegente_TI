import { Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router } from '@angular/router';
import { map } from 'rxjs';
import { AuthService } from '../Usuarios/services/auth.service';
import { IncidentCreateDialogComponent } from './components/incident-create-dialog/incident-create-dialog.component';
import { IncidentTableComponent } from './components/incident-table/incident-table.component';
import { StatCardComponent } from './components/stat-card/stat-card.component';
import { Incident } from './models/incident.model';
import { IncidentService } from './services/incident.service';
import { currentPeriod } from './utils/incident.util';
import { toKpiCards } from './utils/incident-kpi.util';
import { IncidentFilters, filtersFromParams, filtersToParams } from './utils/incident-filters.util';

@Component({
  selector: 'app-incidente',
  standalone: true,
  imports: [StatCardComponent, IncidentTableComponent, IncidentCreateDialogComponent],
  templateUrl: './incidente.component.html',
  styleUrl: './incidente.component.css'
})
export class IncidenteComponent {
  private service = inject(IncidentService);
  private auth = inject(AuthService);
  private router = inject(Router);
  private route = inject(ActivatedRoute);

  /** La ruta /mis-asignados reutiliza este componente con `data: { view: 'technician' }`. */
  readonly isTechnicianView = this.route.snapshot.data['view'] === 'technician';
  private readonly expectedRole = this.isTechnicianView ? 'Técnico' : 'Supervisor';

  // GET /api/incidents ya devuelve solo los asignados cuando el usuario activo es técnico.
  incidents = this.service.incidents;
  loading = this.service.loading;
  error = this.service.error;
  page = this.service.page;
  totalPages = this.service.totalPages;
  totalElements = this.service.totalElements;
  /** Filtros leídos de la URL, para que se puedan enlazar (el Panel los usará) y sobrevivan a recargar. */
  filters = toSignal(this.route.queryParamMap.pipe(map(filtersFromParams)), {
    initialValue: filtersFromParams(this.route.snapshot.queryParamMap),
  });
  // Vienen calculados del backend: no dependen de la página ni de los filtros de la tabla.
  kpis = computed(() => toKpiCards(this.isTechnicianView ? 'TECHNICIAN' : 'SUPERVISOR', this.service.kpis()));
  userName = computed(() => this.auth.activeUser()?.fullName ?? '');
  period = currentPeriod().toUpperCase();
  createOpen = signal(false);

  constructor() {
    effect(() => {
      const user = this.auth.activeUser();
      if (!user) return;
      // El selector de usuario no navega: si el rol activo no corresponde a la vista, cambia de ruta.
      if (user.role !== this.expectedRole) {
        untracked(() => this.router.navigate([this.isTechnicianView ? '/incidentes' : '/mis-asignados']));
        return;
      }
      // Recarga cuando hay (o cambia) el usuario activo: la API exige X-User-Id.
      untracked(() => this.service.loadKpis());
    });

    // La URL manda: cada cambio de usuario, página, filtro o búsqueda pide su página al backend.
    effect(() => {
      const user = this.auth.activeUser();
      const filters = this.filters();
      if (user?.role !== this.expectedRole) return;
      untracked(() => this.service.loadIncidents(filters));
    });
  }

  changePage(page: number): void {
    this.navigate({ ...this.filters(), page });
  }

  /** Escribe los filtros en la URL; la búsqueda no deja una entrada de historial por palabra. */
  changeFilters(filters: IncidentFilters): void {
    this.navigate(filters, filters.q !== this.filters().q);
  }

  private navigate(filters: IncidentFilters, replaceUrl = false): void {
    this.router.navigate([], {
      relativeTo: this.route,
      queryParams: filtersToParams(filters),
      replaceUrl,
    });
  }

  openIncident(incident: Incident): void {
    this.router.navigate(['/incidentes', incident.id]);
  }
}
