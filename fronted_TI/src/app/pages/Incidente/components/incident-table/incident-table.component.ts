import { DatePipe } from '@angular/common';
import { Component, DestroyRef, computed, inject, input, linkedSignal, output } from '@angular/core';
import { Incident, IncidentStatus, IncidentView, Priority, PriorityFilter, StatusFilter } from '../../models/incident.model';
import { PRIORITIES } from '../../utils/incident.util';
import { DEFAULT_FILTERS, IncidentFilters, changeView, statusesOf } from '../../utils/incident-filters.util';
import { PriorityBadgeComponent } from '../priority-badge/priority-badge.component';
import { StatusBadgeComponent } from '../status-badge/status-badge.component';

const SEARCH_DELAY_MS = 300;

type ChipKey = 'pendingClassification' | 'unassigned' | 'pendingReview' | 'open';

const CHIPS: { key: ChipKey; label: string }[] = [
  { key: 'pendingClassification', label: 'Pendientes de clasificación' },
  { key: 'unassigned', label: 'Sin asignar' },
  { key: 'pendingReview', label: 'Soluciones por revisar' },
  { key: 'open', label: 'Solo abiertos' },
];

@Component({
  selector: 'app-incident-table',
  standalone: true,
  imports: [DatePipe, StatusBadgeComponent, PriorityBadgeComponent],
  templateUrl: './incident-table.component.html',
  styleUrl: './incident-table.component.css'
})
export class IncidentTableComponent {
  incidents = input.required<Incident[]>();
  loading = input(false);
  error = input<string | null>(null);
  heading = input('Incidentes');
  subheading = input('Consulta y gestiona el catálogo global de incidencias.');
  showStatusFilter = input(true);
  /** Página visible (empieza en 0) y totales que devuelve el backend. */
  page = input(0);
  totalPages = input(0);
  totalElements = input(0);
  /** Filtros activos. Los aplica el backend: la tabla solo los muestra y pide cambiarlos. */
  filters = input<IncidentFilters>(DEFAULT_FILTERS);
  open = output<Incident>();
  pageChange = output<number>();
  filtersChange = output<IncidentFilters>();

  readonly views: { value: IncidentView; label: string }[] = [
    { value: 'ACTIVE', label: 'Activos' },
    { value: 'FINISHED', label: 'Finalizados' },
    { value: 'ALL', label: 'Todos' },
  ];
  /** Solo los estados de la pestaña activa. */
  statuses = computed<IncidentStatus[]>(() => statusesOf(this.filters().view));
  readonly priorities: Priority[] = PRIORITIES;

  /** Texto del buscador. Conserva lo escrito (espacios incluidos) si coincide con el filtro activo. */
  search = linkedSignal<string, string>({
    source: () => this.filters().q,
    computation: (q, previous) => (previous && previous.value.trim() === q ? previous.value : q),
  });

  /** Filtros sin desplegable propio, a los que se llega por enlace. */
  chips = computed(() => CHIPS.filter((chip) => this.filters()[chip.key]));

  private searchTimer?: ReturnType<typeof setTimeout>;

  constructor() {
    inject(DestroyRef).onDestroy(() => clearTimeout(this.searchTimer));
  }

  clearFilters(): void {
    clearTimeout(this.searchTimer);
    this.search.set('');
    this.filtersChange.emit(DEFAULT_FILTERS);
  }

  /** Espera a que se deje de escribir para no pedir una página por cada tecla. */
  onSearch(event: Event): void {
    this.search.set((event.target as HTMLInputElement).value);
    clearTimeout(this.searchTimer);
    this.searchTimer = setTimeout(() => {
      const q = this.search().trim();
      if (q !== this.filters().q) this.change({ q });
    }, SEARCH_DELAY_MS);
  }

  onView(view: IncidentView): void {
    this.filtersChange.emit(changeView(this.filters(), view));
  }

  onStatus(event: Event): void {
    this.change({ status: (event.target as HTMLSelectElement).value as StatusFilter });
  }

  onPriority(event: Event): void {
    this.change({ priority: (event.target as HTMLSelectElement).value as PriorityFilter });
  }

  removeChip(key: ChipKey): void {
    this.change({ [key]: false });
  }

  /** Si la página pedida ya no existe, "anterior" lleva a la última. */
  previousPage(): void {
    this.pageChange.emit(Math.min(this.page(), this.totalPages()) - 1);
  }

  /** Un filtro nuevo vuelve a la primera página. */
  private change(changes: Partial<IncidentFilters>): void {
    this.filtersChange.emit({ ...this.filters(), ...changes, page: 0 });
  }

  onRowKey(event: Event, incident: Incident): void {
    event.preventDefault();
    this.open.emit(incident);
  }
}
