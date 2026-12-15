import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { SidebarComponent, SidebarUser } from './sidebar.component';

/** RF-1, RF-16: el menú cambia según el rol y el Panel es lo primero que ve el supervisor. */
describe('SidebarComponent', () => {
  const render = (user: SidebarUser): HTMLElement => {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    const fixture = TestBed.createComponent(SidebarComponent);
    fixture.componentRef.setInput('currentUser', user);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  };

  const links = (element: HTMLElement) =>
    Array.from(element.querySelectorAll<HTMLAnchorElement>('nav a.nav-item'), (a) => [
      a.textContent!.trim(),
      a.getAttribute('href'),
    ]);

  it('el supervisor tiene "Panel" como primera opción del menú', () => {
    const menu = links(render({ fullName: 'Ana Sup', role: 'Supervisor' }));

    expect(menu[0]).toEqual(['Panel', '/panel']);
    expect(menu.map(([label]) => label)).toEqual(['Panel', 'Incidentes', 'Registrar incidente', 'Administración']);
  });

  it('el técnico no ve el Panel', () => {
    const menu = links(render({ fullName: 'Luis Tec', role: 'Técnico', area: 'Aplicaciones' }));

    expect(menu).toEqual([['Mis asignados', '/mis-asignados']]);
  });
});
