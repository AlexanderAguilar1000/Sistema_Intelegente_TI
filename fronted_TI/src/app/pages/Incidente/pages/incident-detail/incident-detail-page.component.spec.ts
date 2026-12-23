import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { AuthService } from '../../../Usuarios/services/auth.service';
import { UsuariosService } from '../../../Usuarios/services/user.service';
import { IncidentDetailApiResponse } from '../../models/incident.model';
import { IncidentDetailPageComponent } from './incident-detail-page.component';

/** RF-13 (T-73): el supervisor aprueba o rechaza la solución desde el detalle del incidente resuelto. */
describe('IncidentDetailPageComponent · revisión de la solución', () => {
  let http: HttpTestingController;
  let harness: RouterTestingHarness;

  const supervisor = { id: 1, fullName: 'Ana Gómez', role: 'Supervisor' as const };
  const technician = { id: 7, fullName: 'Marta Ruiz', role: 'Técnico' as const, area: 'Aplicaciones' as const };

  const resolved = (knowledgeStatus: string | null, status = 'RESOLVED'): IncidentDetailApiResponse => ({
    id: 42,
    title: 'Reporte no carga',
    description: 'El reporte mensual no carga',
    status,
    classificationStatus: 'AI_CLASSIFIED',
    type: 'BUG',
    priority: 'HIGH',
    area: 'APPLICATIONS',
    createdBy: 1,
    assignedTo: 7,
    assignedBy: 1,
    solution: 'Se reinició el servicio de reportes y se limpió la caché.',
    closureReason: null,
    createdAt: '2026-12-01T10:00:00Z',
    assignedAt: '2026-12-01T11:00:00Z',
    startedAt: '2026-12-01T12:00:00Z',
    closedAt: '2026-12-02T09:00:00Z',
    knowledgeStatus,
  });

  const host = (): HTMLElement => harness.routeNativeElement!;
  const button = (label: string): HTMLButtonElement | undefined =>
    Array.from(host().querySelectorAll<HTMLButtonElement>('button')).find((b) => b.textContent!.includes(label));
  const text = (): string => host().textContent!.replace(/\s+/g, ' ');

  const open = async (user: typeof supervisor | typeof technician, body: IncidentDetailApiResponse): Promise<void> => {
    TestBed.inject(AuthService).activeUser.set(user);
    harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/incidentes/42');
    http.expectOne('/api/incidents/42').flush(body);
    harness.detectChanges();
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([{ path: 'incidentes/:id', component: IncidentDetailPageComponent }]),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    TestBed.inject(UsuariosService).users.set([supervisor, technician] as never);
  });

  afterEach(() => http.verify());

  const labels: [string, string][] = [
    ['PENDING_REVIEW', 'Pendiente de revisión'],
    ['INDEXED', 'Aprobada e indexada'],
    ['REJECTED', 'Rechazada'],
  ];
  labels.forEach(([code, label]) => {
    it(`muestra "${label}" para una solución ${code}`, async () => {
      await open(supervisor, resolved(code));
      expect(text()).toContain(label);
    });
  });

  it('el supervisor ve "Aprobar e indexar" y "Rechazar" solo con la solución pendiente', async () => {
    await open(supervisor, resolved('PENDING_REVIEW'));
    expect(button('Aprobar e indexar')).toBeDefined();
    expect(button('Rechazar')).toBeDefined();
  });

  ['INDEXED', 'REJECTED'].forEach((code) => {
    it(`no ofrece los botones con la solución ya decidida (${code})`, async () => {
      await open(supervisor, resolved(code));
      expect(button('Aprobar e indexar')).toBeUndefined();
      expect(button('Rechazar')).toBeUndefined();
    });
  });

  it('no ofrece los botones ni el estado en un incidente no resuelto', async () => {
    await open(supervisor, resolved(null, 'IN_PROGRESS'));
    expect(button('Aprobar e indexar')).toBeUndefined();
    expect(text()).not.toContain('Pendiente de revisión');
  });

  it('el técnico no ve los botones', async () => {
    await open(technician, resolved('PENDING_REVIEW'));
    expect(button('Aprobar e indexar')).toBeUndefined();
    expect(button('Rechazar')).toBeUndefined();
  });

  it('aprobar llama al backend y pinta la solución como indexada', async () => {
    await open(supervisor, resolved('PENDING_REVIEW'));
    button('Aprobar e indexar')!.click();

    http.expectOne({ method: 'POST', url: '/api/incidents/42/solution/approval' }).flush(resolved('INDEXED'));
    harness.detectChanges();

    expect(text()).toContain('Aprobada e indexada');
    expect(button('Aprobar e indexar')).toBeUndefined();
  });

  it('rechazar llama al backend y retira los botones', async () => {
    await open(supervisor, resolved('PENDING_REVIEW'));
    button('Rechazar')!.click();

    http.expectOne({ method: 'POST', url: '/api/incidents/42/solution/rejection' }).flush(resolved('REJECTED'));
    harness.detectChanges();

    expect(text()).toContain('Rechazada');
    expect(button('Rechazar')).toBeUndefined();
  });

  it('si la aprobación falla (error HTTP) avisa y deja el botón disponible', async () => {
    await open(supervisor, resolved('PENDING_REVIEW'));
    button('Aprobar e indexar')!.click();

    http
      .expectOne('/api/incidents/42/solution/approval')
      .flush({ errorCode: 'X', message: 'No se pudo indexar la solución.' }, { status: 503, statusText: 'Unavailable' });
    harness.detectChanges();

    expect(host().querySelector('[role="alert"]')!.textContent).toContain('No se pudo indexar la solución.');
    expect(button('Aprobar e indexar')!.disabled).toBeFalse();
  });

  it('si el backend devuelve el incidente aún pendiente avisa y deja el botón disponible', async () => {
    await open(supervisor, resolved('PENDING_REVIEW'));
    button('Aprobar e indexar')!.click();

    http.expectOne('/api/incidents/42/solution/approval').flush(resolved('PENDING_REVIEW'));
    harness.detectChanges();

    expect(host().querySelector('[role="alert"]')!.textContent).toContain('No se pudo indexar');
    expect(button('Aprobar e indexar')!.disabled).toBeFalse();
  });
});
