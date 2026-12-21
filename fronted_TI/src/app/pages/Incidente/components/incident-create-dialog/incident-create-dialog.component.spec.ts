import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { IncidentCreateDialogComponent } from './incident-create-dialog.component';

/** RF-3 (T-65): el diálogo explica por qué el incidente quedó pendiente; solo traduce el código. */
describe('IncidentCreateDialogComponent', () => {
  let fixture: ComponentFixture<IncidentCreateDialogComponent>;
  let http: HttpTestingController;

  const INSUFFICIENT = 'La descripción no tiene detalle suficiente para clasificarlo';

  const response = (overrides: Record<string, unknown>) => ({
    id: 5,
    title: 'qqqq',
    description: 'qqqq',
    status: 'REGISTERED',
    classificationStatus: 'PENDING',
    type: null,
    priority: null,
    area: null,
    createdBy: 1,
    assignedTo: null,
    assignedToName: null,
    createdAt: '2026-12-21T10:00:00Z',
    pendingReason: null,
    ...overrides,
  });

  const successText = (): string =>
    fixture.nativeElement.querySelector('.success')?.textContent ?? '';

  /** Rellena el formulario, lo envía y devuelve el texto del aviso de éxito. */
  const register = (body: Record<string, unknown>): string => {
    fixture.componentInstance.form.setValue({ title: 'qqqq', description: 'qqqq' });
    fixture.componentInstance.submit();
    http.expectOne((r) => r.method === 'POST' && r.url === '/api/incidents').flush(body);
    fixture.detectChanges();
    return successText();
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [IncidentCreateDialogComponent],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(IncidentCreateDialogComponent);
    fixture.componentRef.setInput('open', true);
    fixture.detectChanges();
  });

  it('con INSUFFICIENT_INFORMATION explica que la descripción no tiene detalle suficiente', () => {
    const text = register(response({ pendingReason: 'INSUFFICIENT_INFORMATION' }));

    expect(text).toContain(INSUFFICIENT);
    expect(text).not.toContain('fue clasificado por IA');
  });

  it('con AI_FAILED muestra el aviso genérico de pendiente', () => {
    const text = register(response({ pendingReason: 'AI_FAILED' }));

    expect(text).toContain('pendiente de clasificación');
    expect(text).not.toContain(INSUFFICIENT);
  });

  it('con pendingReason nulo sigue mostrando que fue clasificado por IA', () => {
    const text = register(
      response({
        classificationStatus: 'AI_CLASSIFIED',
        type: 'BUG',
        priority: 'HIGH',
        area: 'APPLICATIONS',
        pendingReason: null,
      }),
    );

    expect(text).toContain('fue clasificado por IA');
    expect(text).not.toContain(INSUFFICIENT);
  });
});
