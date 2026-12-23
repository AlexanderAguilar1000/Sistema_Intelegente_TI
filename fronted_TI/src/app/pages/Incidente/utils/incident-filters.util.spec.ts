import { convertToParamMap } from '@angular/router';
import { DEFAULT_FILTERS, changeView, filtersFromParams, filtersToParams, statusesOf } from './incident-filters.util';

/** RF-8: los filtros viajan igual en la URL y en la consulta al backend. */
describe('filtros del listado', () => {
  const read = (params: Record<string, string>) => filtersFromParams(convertToParamMap(params));

  it('sin parámetros no hay filtros y se pide la primera página', () => {
    expect(read({})).toEqual(DEFAULT_FILTERS);
    expect(filtersToParams(DEFAULT_FILTERS)).toEqual({});
  });

  it('lee y escribe todos los filtros con los códigos del backend', () => {
    const params = {
      page: '2',
      priority: 'HIGH',
      status: 'IN_PROGRESS',
      q: 'correo',
      classification: 'PENDING',
      unassigned: 'true',
      pendingReview: 'true',
      open: 'true',
    };

    const filters = read(params);

    expect(filters).toEqual({
      view: 'FINISHED',
      page: 2,
      priority: 'Alta',
      status: 'En progreso',
      q: 'correo',
      pendingClassification: true,
      unassigned: true,
      pendingReview: true,
      open: true,
    });
    expect(filtersToParams(filters)).toEqual(params);
  });

  it('ignora los valores de la URL que no entiende', () => {
    const filters = read({
      page: '-1',
      priority: 'URGENTE',
      status: 'toString',
      classification: 'OTRA',
      unassigned: 'si',
      open: 'quizas',
    });

    expect(filters).toEqual(DEFAULT_FILTERS);
    expect(read({ page: '1.5' }).page).toBe(0);
  });

  describe('vista (pestañas)', () => {
    it('sin vista en la URL se abre Activos', () => {
      expect(read({}).view).toBe('ACTIVE');
      expect(read({ priority: 'HIGH' }).view).toBe('ACTIVE');
    });

    it('deduce Finalizados si los filtros solo tienen resultados ahí', () => {
      expect(read({ pendingReview: 'true' }).view).toBe('FINISHED');
      expect(read({ status: 'RESOLVED' }).view).toBe('FINISHED');
      expect(read({ status: 'CLOSED_WITHOUT_SOLUTION' }).view).toBe('FINISHED');
      expect(read({ status: 'IN_PROGRESS' }).view).toBe('ACTIVE');
    });

    it('la vista explícita de la URL manda sobre la deducida', () => {
      expect(read({ view: 'ALL' }).view).toBe('ALL');
      expect(read({ view: 'FINISHED' }).view).toBe('FINISHED');
      expect(read({ view: 'ALL', status: 'RESOLVED' }).view).toBe('ALL');
    });

    it('ignora una vista que no entiende', () => {
      expect(read({ view: 'OTRA' }).view).toBe('ACTIVE');
      expect(read({ view: 'toString' }).view).toBe('ACTIVE');
    });

    it('en la URL omite la vista cuando coincide con la deducida', () => {
      expect(filtersToParams({ ...DEFAULT_FILTERS, view: 'ACTIVE' })).toEqual({});
      expect(filtersToParams({ ...DEFAULT_FILTERS, view: 'FINISHED', pendingReview: true })).toEqual({ pendingReview: 'true' });
      expect(filtersToParams({ ...DEFAULT_FILTERS, view: 'FINISHED' })).toEqual({ view: 'FINISHED' });
      expect(filtersToParams({ ...DEFAULT_FILTERS, view: 'ALL' })).toEqual({ view: 'ALL' });
    });

    it('lo que se escribe en la URL se lee igual', () => {
      for (const view of ['ACTIVE', 'FINISHED', 'ALL'] as const) {
        const filters = { ...DEFAULT_FILTERS, view, priority: 'Alta' as const };
        expect(read(filtersToParams(filters) as Record<string, string>)).toEqual(filters);
      }
    });
  });

  describe('cambio de pestaña', () => {
    it('vuelve a la primera página y conserva búsqueda y prioridad', () => {
      const result = changeView({ ...DEFAULT_FILTERS, page: 3, q: 'correo', priority: 'Alta' }, 'FINISHED');

      expect(result).toEqual({ ...DEFAULT_FILTERS, view: 'FINISHED', page: 0, q: 'correo', priority: 'Alta' });
    });

    it('quita un estado que no pertenece a la nueva pestaña y conserva el que sí', () => {
      expect(changeView({ ...DEFAULT_FILTERS, status: 'En progreso' }, 'FINISHED').status).toBe('all');
      expect(changeView({ ...DEFAULT_FILTERS, view: 'ALL', status: 'Resuelto' }, 'ACTIVE').status).toBe('all');
      expect(changeView({ ...DEFAULT_FILTERS, view: 'ALL', status: 'Resuelto' }, 'FINISHED').status).toBe('Resuelto');
      expect(changeView({ ...DEFAULT_FILTERS, status: 'Asignado' }, 'ALL').status).toBe('Asignado');
    });

    it('cada pestaña solo ofrece sus estados', () => {
      expect(statusesOf('ACTIVE')).toEqual(['Registrado', 'Asignado', 'En progreso']);
      expect(statusesOf('FINISHED')).toEqual(['Resuelto', 'Cerrado sin solución']);
      expect(statusesOf('ALL').length).toBe(5);
    });
  });
});
