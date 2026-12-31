import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { InicioComponent } from './inicio.component';

/** RF-17: la página de inicio solo pide elegir usuario cuando se quiere entrar. */
describe('InicioComponent', () => {
  const render = () => {
    const fixture = TestBed.createComponent(InicioComponent);
    fixture.detectChanges();
    return fixture;
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
  });

  it('no abre el selector de usuario por sí sola', () => {
    const page = render().nativeElement as HTMLElement;

    expect(page.querySelector('[role="dialog"]')).toBeNull();
  });

  it('abre el selector al pulsar cualquier botón de entrada', () => {
    const fixture = render();
    const page = fixture.nativeElement as HTMLElement;
    const buttons = Array.from(page.querySelectorAll<HTMLButtonElement>('.inicio button'));

    expect(buttons.length).toBe(6);
    for (const button of buttons) {
      fixture.componentInstance.selectorOpen.set(false);
      button.click();
      expect(fixture.componentInstance.selectorOpen()).withContext(button.textContent!).toBeTrue();
    }
  });
});
