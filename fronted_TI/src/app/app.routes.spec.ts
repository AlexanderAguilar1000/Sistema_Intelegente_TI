import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { routes } from './app.routes';
import { AppUser } from './pages/Usuarios/models/user.model';
import { AuthService } from './pages/Usuarios/services/auth.service';
import { homeRouteFor } from './pages/Usuarios/utils/user.util';

/** RF-1, RF-16: el Panel es la entrada del supervisor y el técnico no puede abrirlo. */
describe('rutas de la aplicación', () => {
  const supervisor: AppUser = { id: 1, fullName: 'Ana Sup', role: 'Supervisor' };
  const technician: AppUser = { id: 2, fullName: 'Luis Tec', role: 'Técnico' };

  let harness: RouterTestingHarness;

  /** Entra como `user` en `url` y devuelve la URL en la que acaba. */
  const visit = async (user: AppUser, url: string): Promise<string> => {
    TestBed.inject(AuthService).activeUser.set(user);
    harness = await RouterTestingHarness.create();
    await harness.navigateByUrl(url);
    harness.detectChanges();
    return TestBed.inject(Router).url;
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter(routes)],
    });
  });

  afterEach(() => TestBed.inject(HttpTestingController).match(() => true));

  it('la raíz muestra la página de inicio sin redirigir, haya o no usuario (RF-17)', async () => {
    expect(await visit(supervisor, '/')).toBe('/');
  });

  it('la página de entrada del supervisor es el Panel', () => {
    expect(homeRouteFor(supervisor)).toBe('/panel');
  });

  it('la página de entrada del técnico es "Mis asignados"', () => {
    expect(homeRouteFor(technician)).toBe('/mis-asignados');
  });

  it('el supervisor abre el Panel', async () => {
    expect(await visit(supervisor, '/panel')).toBe('/panel');
  });

  it('el técnico que intenta abrir el Panel acaba en "Mis asignados"', async () => {
    expect(await visit(technician, '/panel')).toBe('/mis-asignados');
  });

  it('el supervisor que abre "Mis asignados" vuelve al Panel', async () => {
    expect(await visit(supervisor, '/mis-asignados')).toBe('/panel');
  });
});
