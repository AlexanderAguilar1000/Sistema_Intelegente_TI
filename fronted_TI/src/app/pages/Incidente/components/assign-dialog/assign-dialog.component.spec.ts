import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { UsuariosService } from '../../../Usuarios/services/user.service';
import { IncidentDetail } from '../../models/incident.model';
import { AssignDialogComponent } from './assign-dialog.component';

/** RF-7 (T-61): no se puede confirmar la reasignación al técnico que ya es responsable. */
describe('AssignDialogComponent', () => {
  let fixture: ComponentFixture<AssignDialogComponent>;
  let http: HttpTestingController;

  const incident = (assignedTo: number | null) =>
    ({ id: 42, area: 'Aplicaciones', assignedTo }) as IncidentDetail;

  const host = (): HTMLElement => fixture.nativeElement;
  const confirm = () => host().querySelector<HTMLButtonElement>('.footer .btn-primary')!;
  const pick = (index: number) => {
    host().querySelectorAll<HTMLElement>('app-user-option button')[index].click();
    fixture.detectChanges();
  };

  const open = (assignedTo: number | null) => {
    fixture = TestBed.createComponent(AssignDialogComponent);
    fixture.componentRef.setInput('incident', incident(assignedTo));
    fixture.componentRef.setInput('open', true);
    fixture.detectChanges();
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [AssignDialogComponent],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    TestBed.inject(UsuariosService).users.set([
      { id: 7, fullName: 'Marta Ruiz', role: 'Técnico', area: 'Aplicaciones' },
      { id: 8, fullName: 'Luis Pérez', role: 'Técnico', area: 'Aplicaciones' },
    ]);
  });

  afterEach(() => http.verify());

  it('desactiva el botón de confirmar mientras la selección sea el técnico actual', () => {
    open(7);
    expect(confirm().disabled).toBeTrue();

    pick(1);
    expect(confirm().disabled).toBeFalse();

    pick(0);
    expect(confirm().disabled).toBeTrue();
  });

  it('no envía la petición si se intenta confirmar el técnico actual', () => {
    open(7);
    fixture.componentInstance.submit();
    http.expectNone('/api/incidents/42/assignment');
  });

  it('permite confirmar la primera asignación al elegir un técnico', () => {
    open(null);
    expect(confirm().disabled).toBeTrue();

    pick(0);
    expect(confirm().disabled).toBeFalse();
  });
});
