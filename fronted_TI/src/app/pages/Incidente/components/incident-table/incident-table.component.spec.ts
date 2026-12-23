import { ComponentFixture, TestBed, fakeAsync, tick } from '@angular/core/testing';
import { Incident } from '../../models/incident.model';
import { DEFAULT_FILTERS, IncidentFilters } from '../../utils/incident-filters.util';
import { IncidentTableComponent } from './incident-table.component';

/** RF-8: paginador y filtros de la tabla; quien pide los datos es la página. */
describe('IncidentTableComponent (paginación y filtros)', () => {
  let fixture: ComponentFixture<IncidentTableComponent>;
  let element: HTMLElement;
  let pages: number[];
  let changes: IncidentFilters[];

  const incident: Incident = {
    id: 7,
    code: 'INC-2026-0007',
    title: 'Reporte no carga',
    description: 'Error 500',
    status: 'Registrado',
    createdAt: '2026-11-20T10:00:00Z',
    pendingClassification: true,
  };

  const render = (incidents: Incident[], page: number, totalPages: number, totalElements: number): void => {
    fixture.componentRef.setInput('incidents', incidents);
    fixture.componentRef.setInput('page', page);
    fixture.componentRef.setInput('totalPages', totalPages);
    fixture.componentRef.setInput('totalElements', totalElements);
    fixture.detectChanges();
  };

  const button = (label: string): HTMLButtonElement =>
    element.querySelector<HTMLButtonElement>(`button[aria-label="${label}"]`)!;

  beforeEach(() => {
    fixture = TestBed.createComponent(IncidentTableComponent);
    element = fixture.nativeElement as HTMLElement;
    pages = [];
    changes = [];
    fixture.componentInstance.pageChange.subscribe((page) => pages.push(page));
    fixture.componentInstance.filtersChange.subscribe((filters) => changes.push(filters));
  });

  it('muestra la página actual, el total de páginas y el total de incidentes', () => {
    render([incident], 0, 3, 41);

    expect(element.querySelector('.pager')?.textContent).toContain('Página 1 de 3');
    expect(element.querySelector('.count')?.textContent?.trim()).toBe('41');
    expect(button('Página anterior').disabled).toBeTrue();
    expect(button('Página siguiente').disabled).toBeFalse();
  });

  it('pide la página siguiente y la anterior', () => {
    render([incident], 1, 3, 41);

    button('Página siguiente').click();
    button('Página anterior').click();

    expect(pages).toEqual([2, 0]);
  });

  it('no permite avanzar desde la última página', () => {
    render([incident], 2, 3, 41);

    expect(button('Página siguiente').disabled).toBeTrue();
  });

  it('sin resultados muestra el aviso y oculta el paginador', () => {
    render([], 0, 0, 0);

    expect(element.querySelector('.empty-state')?.textContent).toContain('No hay incidentes');
    expect(element.querySelector('.pager')).toBeNull();
  });

  const setFilters = (filters: Partial<IncidentFilters>): void => {
    fixture.componentRef.setInput('filters', { ...DEFAULT_FILTERS, ...filters });
    fixture.detectChanges();
  };

  const select = (label: string, value: string): void => {
    const element_ = element.querySelector<HTMLSelectElement>(`select[aria-label="${label}"]`)!;
    element_.value = value;
    element_.dispatchEvent(new Event('change'));
  };

  const searchBox = (): HTMLInputElement => element.querySelector<HTMLInputElement>('.search input')!;

  const type = (text: string): void => {
    searchBox().value = text;
    searchBox().dispatchEvent(new Event('input'));
    fixture.detectChanges();
  };

  it('pide prioridad y estado al backend y vuelve a la primera página', () => {
    render([incident], 2, 3, 41);
    setFilters({ page: 2, view: 'ALL' });

    select('Filtrar por prioridad', 'Alta');
    select('Filtrar por estado', 'Resuelto');

    expect(changes).toEqual([
      { ...DEFAULT_FILTERS, view: 'ALL', priority: 'Alta' },
      { ...DEFAULT_FILTERS, view: 'ALL', status: 'Resuelto' },
    ]);
    // No filtra en el navegador: sigue pintando lo que llegó.
    expect(element.querySelectorAll('tbody tr').length).toBe(1);
  });

  it('pide la búsqueda una sola vez cuando se deja de escribir', fakeAsync(() => {
    render([incident], 0, 1, 1);

    type('no');
    tick(100);
    type('no existe ');
    tick(299);
    expect(changes).toEqual([]);
    tick(1);

    expect(changes).toEqual([{ ...DEFAULT_FILTERS, q: 'no existe' }]);
    expect(element.querySelectorAll('tbody tr').length).toBe(1);

    // Al volver el filtro desde la URL no se pierde el espacio que se está escribiendo.
    setFilters({ q: 'no existe' });
    expect(searchBox().value).toBe('no existe ');
  }));

  it('muestra los filtros que llegan de fuera', () => {
    render([incident], 0, 1, 1);
    setFilters({ q: 'correo', priority: 'Media', status: 'Asignado' });

    const value = (label: string): string =>
      element.querySelector<HTMLSelectElement>(`select[aria-label="${label}"]`)!.value;
    expect(searchBox().value).toBe('correo');
    expect(value('Filtrar por prioridad')).toBe('Media');
    expect(value('Filtrar por estado')).toBe('Asignado');
  });

  it('deja ver y quitar los filtros que no tienen desplegable', () => {
    render([incident], 0, 1, 1);
    setFilters({ pendingClassification: true, unassigned: true, pendingReview: true, open: true });

    expect(element.querySelectorAll('.chip').length).toBe(4);
    button('Quitar filtro Sin asignar').click();
    button('Quitar filtro Solo abiertos').click();

    expect(changes).toEqual([
      { ...DEFAULT_FILTERS, pendingClassification: true, pendingReview: true, open: true },
      { ...DEFAULT_FILTERS, pendingClassification: true, unassigned: true, pendingReview: true },
    ]);
  });

  it('limpiar quita todos los filtros y descarta la búsqueda a medio escribir', fakeAsync(() => {
    render([incident], 0, 1, 1);
    setFilters({ priority: 'Alta', unassigned: true });
    type('cor');

    button('Limpiar filtros').click();
    fixture.detectChanges();
    tick(300);

    expect(changes).toEqual([DEFAULT_FILTERS]);
    expect(searchBox().value).toBe('');
  }));

  it('el ojo de la columna Acciones abre el detalle una sola vez', () => {
    render([incident], 0, 1, 1);
    const opened: Incident[] = [];
    fixture.componentInstance.open.subscribe((value) => opened.push(value));

    button('Ver detalle de INC-2026-0007').click();

    expect(element.querySelector('th.actions-col')?.textContent?.trim()).toBe('Acciones');
    expect(opened).toEqual([incident]);
  });

  it('desde una página que ya no existe vuelve a la última', () => {
    render([], 7, 3, 41);

    button('Página anterior').click();

    expect(pages).toEqual([2]);
  });

  it('mantiene la misma altura con 0, 1, 3 o 20 incidentes, cargando o con error', () => {
    const some = (count: number): Incident[] =>
      Array.from({ length: count }, (_, i) => ({ ...incident, id: i + 1 }));
    const height = (): number => element.querySelector('.card')!.getBoundingClientRect().height;

    const heights = [0, 1, 3, 20].map((count) => {
      render(some(count), 0, count ? 1 : 0, count);
      return height();
    });
    fixture.componentRef.setInput('loading', true);
    fixture.detectChanges();
    heights.push(height());
    fixture.componentRef.setInput('loading', false);
    fixture.componentRef.setInput('error', 'No se pudo cargar la lista de incidentes.');
    fixture.detectChanges();
    heights.push(height());

    expect(heights).toEqual(heights.map(() => heights[0]));
  });

  it('indica en el pie cuántos incidentes se muestran del total', () => {
    render([incident], 0, 3, 41);

    expect(element.querySelector('.table-footer')?.textContent).toContain('Mostrando 1 de 41 incidentes');
  });

  describe('pestañas de vista (RF-8)', () => {
    const tabs = (): HTMLButtonElement[] =>
      Array.from(element.querySelectorAll<HTMLButtonElement>('[role="tab"]'));
    const statusOptions = (): string[] =>
      Array.from(
        element.querySelectorAll<HTMLOptionElement>('select[aria-label="Filtrar por estado"] option'),
        (o) => o.value,
      );

    it('ofrece Activos, Finalizados y Todos con Activos seleccionada por defecto', () => {
      render([incident], 0, 1, 1);

      expect(tabs().map((t) => t.textContent?.trim())).toEqual(['Activos', 'Finalizados', 'Todos']);
      expect(tabs().map((t) => t.getAttribute('aria-selected'))).toEqual(['true', 'false', 'false']);
    });

    it('marca la pestaña de la vista activa', () => {
      render([incident], 0, 1, 1);
      setFilters({ view: 'FINISHED' });

      expect(tabs().map((t) => t.getAttribute('aria-selected'))).toEqual(['false', 'true', 'false']);
    });

    it('al cambiar de pestaña pide la primera página con esa vista y conserva búsqueda y prioridad', () => {
      render([incident], 2, 3, 41);
      setFilters({ page: 2, q: 'correo', priority: 'Alta' });

      tabs()[1].click();

      expect(changes).toEqual([{ ...DEFAULT_FILTERS, view: 'FINISHED', page: 0, q: 'correo', priority: 'Alta' }]);
    });

    it('al cambiar de pestaña quita un estado que no pertenece a ella', () => {
      render([incident], 0, 1, 1);
      setFilters({ status: 'En progreso' });

      tabs()[1].click();

      expect(changes[0].status).toBe('all');
    });

    it('el filtro Estado solo ofrece los de la pestaña', () => {
      render([incident], 0, 1, 1);
      expect(statusOptions()).toEqual(['all', 'Registrado', 'Asignado', 'En progreso']);

      setFilters({ view: 'FINISHED' });
      expect(statusOptions()).toEqual(['all', 'Resuelto', 'Cerrado sin solución']);

      setFilters({ view: 'ALL' });
      expect(statusOptions().length).toBe(6);
    });

    it('el título ya no dice "Todos los incidentes"', () => {
      render([incident], 0, 1, 1);

      expect(element.querySelector('h2')?.textContent).not.toContain('Todos los incidentes');
    });

    it('limpiar filtros desde otra pestaña vuelve a Activos', () => {
      render([incident], 0, 1, 1);
      setFilters({ view: 'ALL', priority: 'Alta' });

      button('Limpiar filtros').click();

      expect(changes).toEqual([DEFAULT_FILTERS]);
      expect(DEFAULT_FILTERS.view).toBe('ACTIVE');
    });
  });
});
