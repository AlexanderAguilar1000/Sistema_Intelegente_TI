import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { AuthService } from '../../../Usuarios/services/auth.service';
import { UsuariosService } from '../../../Usuarios/services/user.service';
import { IncidentDetailApiResponse, PendingReason } from '../../models/incident.model';
import { IncidentDetailPageComponent } from './incident-detail-page.component';

/** RF-4 (T-75): el detalle avisa por qué el reintento de clasificación no clasificó. */
describe('IncidentDetailPageComponent · reintento de clasificación', () => {
  let http: HttpTestingController;
  let harness: RouterTestingHarness;

  const supervisor = { id: 1, fullName: 'Ana Gómez', role: 'Supervisor' as const };
  const retryUrl = '/api/incidents/42/classification/retry';
  const insufficient = 'La descripción no tiene detalle suficiente para clasificarlo';
  const failed = 'La IA no pudo clasificar el incidente. Puedes reintentar o clasificarlo a mano.';

  const pending = (pendingReason?: PendingReason | null): IncidentDetailApiResponse => ({
    id: 42,
    title: 'Reporte no carga',
    description: 'qqqq',
    status: 'REGISTERED',
    classificationStatus: 'PENDING',
    type: null,
    priority: null,
    area: null,
    createdBy: 1,
    assignedTo: null,
    assignedBy: null,
    solution: null,
    closureReason: null,
    createdAt: '2026-12-01T10:00:00Z',
    assignedAt: null,
    startedAt: null,
    closedAt: null,
    knowledgeStatus: null,
    pendingReason,
  });

  const classified = (): IncidentDetailApiResponse => ({
    ...pending(null),
    classificationStatus: 'AI_CLASSIFIED',
    type: 'BUG',
    priority: 'HIGH',
    area: 'APPLICATIONS',
  });

  const host = (): HTMLElement => harness.routeNativeElement!;
  const text = (): string => host().textContent!.replace(/\s+/g, ' ');
  const retryButton = (): HTMLButtonElement | undefined =>
    Array.from(host().querySelectorAll<HTMLButtonElement>('button')).find((b) =>
      b.textContent!.includes('Reintentar clasificación IA'),
    );

  const retry = (body: IncidentDetailApiResponse): void => {
    retryButton()!.click();
    http.expectOne({ method: 'POST', url: retryUrl }).flush(body);
    harness.detectChanges();
  };

  beforeEach(async () => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([{ path: 'incidentes/:id', component: IncidentDetailPageComponent }]),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    TestBed.inject(UsuariosService).users.set([supervisor] as never);
    TestBed.inject(AuthService).activeUser.set(supervisor);
    harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/incidentes/42');
    http.expectOne('/api/incidents/42').flush(pending());
    harness.detectChanges();
  });

  afterEach(() => http.verify());

  it('no muestra ningún aviso antes de reintentar', () => {
    expect(text()).not.toContain(insufficient);
    expect(text()).not.toContain(failed);
  });

  it('con INSUFFICIENT_INFORMATION explica que falta detalle en la descripción', () => {
    retry(pending('INSUFFICIENT_INFORMATION'));

    expect(host().querySelector('[role="alert"]')!.textContent).toContain(insufficient);
    expect(text()).not.toContain(failed);
  });

  it('con AI_FAILED avisa de que puede reintentar o clasificar a mano', () => {
    retry(pending('AI_FAILED'));

    expect(host().querySelector('[role="alert"]')!.textContent).toContain(failed);
    expect(text()).not.toContain(insufficient);
    expect(retryButton()!.disabled).toBeFalse();
  });

  it('con pendingReason nulo muestra el incidente clasificado y ningún aviso', () => {
    retry(pending('AI_FAILED'));
    retry(classified());

    expect(text()).toContain('Clasificado por IA');
    expect(host().querySelector('[role="alert"]')).toBeNull();
    expect(retryButton()).toBeUndefined();
  });

  it('si el siguiente reintento falla por HTTP solo muestra ese error', () => {
    retry(pending('AI_FAILED'));
    retryButton()!.click();
    http
      .expectOne(retryUrl)
      .flush({ errorCode: 'X', message: 'El incidente ya está clasificado.' }, { status: 409, statusText: 'Conflict' });
    harness.detectChanges();

    expect(text()).toContain('El incidente ya está clasificado.');
    expect(text()).not.toContain(failed);
  });
});
