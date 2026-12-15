import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, Router, RouterStateSnapshot, UrlTree, provideRouter } from '@angular/router';
import { AuthService } from '../../pages/Usuarios/services/auth.service';
import { roleGuard } from './role.guard';

/** RF-1, RF-16: la guarda de ruta reserva cada pantalla a su rol. */
describe('roleGuard', () => {
  const supervisor = { id: 1, fullName: 'Ana Sup', role: 'Supervisor' } as const;
  const technician = { id: 2, fullName: 'Luis Tec', role: 'Técnico' } as const;

  const run = (role: 'Supervisor' | 'Técnico') =>
    TestBed.runInInjectionContext(() =>
      roleGuard(role, '/mis-asignados')({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot),
    );

  beforeEach(() => TestBed.configureTestingModule({ providers: [provideRouter([])] }));

  it('deja pasar al rol indicado', () => {
    TestBed.inject(AuthService).activeUser.set(supervisor);

    expect(run('Supervisor')).toBeTrue();
  });

  it('manda al resto de roles a la ruta alternativa', () => {
    TestBed.inject(AuthService).activeUser.set(technician);

    const result = run('Supervisor');

    expect(result instanceof UrlTree).toBeTrue();
    expect(TestBed.inject(Router).serializeUrl(result as UrlTree)).toBe('/mis-asignados');
  });

  it('sin usuario activo deja pasar: el selector se abre solo', () => {
    expect(run('Supervisor')).toBeTrue();
  });
});
