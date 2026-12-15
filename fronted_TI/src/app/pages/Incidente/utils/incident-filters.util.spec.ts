import { convertToParamMap } from '@angular/router';
import { DEFAULT_FILTERS, filtersFromParams, filtersToParams } from './incident-filters.util';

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
      unindexed: 'true',
      open: 'true',
    };

    const filters = read(params);

    expect(filters).toEqual({
      page: 2,
      priority: 'Alta',
      status: 'En progreso',
      q: 'correo',
      pendingClassification: true,
      unassigned: true,
      unindexed: true,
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
});
