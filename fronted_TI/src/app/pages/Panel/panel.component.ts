import { Component, computed, effect, inject, untracked } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AuthService } from '../Usuarios/services/auth.service';
import { PriorityBadgeComponent } from '../Incidente/components/priority-badge/priority-badge.component';
import { StatCardComponent } from '../Incidente/components/stat-card/stat-card.component';
import { AREA_LABEL, PRIORITY_LABEL } from '../Incidente/utils/incident-api.util';
import { currentPeriod } from '../Incidente/utils/incident.util';
import { SummaryService } from './services/summary.service';
import { attentionText, barWidths, toActionCards, toPriorityBars } from './utils/summary.util';

/** Panel del supervisor (RF-16): monitoreo de lo que requiere su atención. Solo pinta el resumen del backend. */
@Component({
  selector: 'app-panel',
  standalone: true,
  imports: [RouterLink, StatCardComponent, PriorityBadgeComponent],
  templateUrl: './panel.component.html',
  styleUrl: './panel.component.css',
})
export class PanelComponent {
  private service = inject(SummaryService);
  private auth = inject(AuthService);

  readonly summary = this.service.summary;
  readonly loading = this.service.loading;
  readonly error = this.service.error;
  readonly period = currentPeriod().toUpperCase();

  readonly cards = computed(() => toActionCards(this.summary()?.actionCounts ?? null));

  /** Alertas ya ordenadas por el backend; aquí solo se traducen a texto. */
  readonly alerts = computed(() =>
    (this.summary()?.attention.items ?? []).map((item) => ({
      id: item.id,
      code: item.code,
      title: item.title,
      priority: item.priority ? PRIORITY_LABEL[item.priority] : undefined,
      text: attentionText(item),
    })),
  );
  readonly alertsTotal = computed(() => this.summary()?.attention.total ?? 0);

  readonly technicianBars = computed(() => {
    const load = this.summary()?.technicianLoad ?? [];
    const widths = barWidths(load.map((t) => t.activeIncidents));
    return load.map((t, i) => ({
      id: t.technicianId,
      name: t.fullName,
      area: AREA_LABEL[t.area] ?? t.area,
      value: t.activeIncidents,
      width: widths[i],
    }));
  });

  readonly priorityBars = computed(() => toPriorityBars(this.summary()?.priorityDistribution ?? {}));

  constructor() {
    // La API exige X-User-Id y solo responde al supervisor: se pide cuando hay (o cambia) ese usuario.
    effect(() => {
      if (this.auth.activeUser()?.role === 'Supervisor') untracked(() => this.service.loadSummary());
    });
  }

  reload(): void {
    this.service.loadSummary();
  }
}
