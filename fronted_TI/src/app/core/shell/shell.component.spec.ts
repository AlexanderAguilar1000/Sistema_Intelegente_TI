import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { AuthService } from '../../pages/Usuarios/services/auth.service';
import { ShellComponent } from './shell.component';

describe('ShellComponent', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
  });

  it('se crea', () => {
    expect(TestBed.createComponent(ShellComponent).componentInstance).toBeTruthy();
  });

  it('muestra el menú y el nombre del sistema', () => {
    const fixture = TestBed.createComponent(ShellComponent);
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.querySelector('.brand-title')?.textContent).toContain('Gestión de Incidentes TI');
  });

  it('"Cerrar sesión" borra el usuario activo y vuelve a la página de inicio (RF-17)', async () => {
    const auth = TestBed.inject(AuthService);
    auth.switchUser({ id: 1, fullName: 'Ana Sup', role: 'Supervisor' });
    const router = TestBed.inject(Router);
    const navigate = spyOn(router, 'navigateByUrl').and.resolveTo(true);
    const fixture = TestBed.createComponent(ShellComponent);
    fixture.detectChanges();

    (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>('.logout')!.click();
    await fixture.whenStable();

    expect(navigate).toHaveBeenCalledWith('/');
    expect(auth.activeUser()).toBeNull();
    expect(sessionStorage.getItem('activeUser')).toBeNull();
  });
});
