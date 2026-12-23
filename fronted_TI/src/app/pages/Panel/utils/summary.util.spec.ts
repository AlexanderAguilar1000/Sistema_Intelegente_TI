import { convertToParamMap } from '@angular/router';
import { DEFAULT_FILTERS, filtersFromParams } from '../../Incidente/utils/incident-filters.util';
import { ActionCountsApiResponse, AttentionItemApiResponse } from '../models/summary.model';
import { attentionText, barWidths, toActionCards, toPriorityBars } from './summary.util';

/** RF-16: el Panel pinta lo que calcula el backend; aquí solo se da formato. */
describe('utilidades del Panel', () => {
  const counts: ActionCountsApiResponse = {
    unassigned: 4,
    highPriorityOpen: 2,
    pendingClassification: 1,
    pendingReview: 12,
  };

  describe('toActionCards', () => {
    it('muestra las cuatro tarjetas de acción con los valores recibidos', () => {
      const cards = toActionCards(counts);

      expect(cards.map((c) => [c.label, c.value])).toEqual([
        ['Sin asignar', '04'],
        ['Alta prioridad', '02'],
        ['Pendientes de clasificación', '01'],
        ['Soluciones por revisar', '12'],
      ]);
    });

    it('cada tarjeta enlaza con el listado y su filtro, con los mismos códigos de la URL', () => {
      const filters = toActionCards(counts).map((c) => filtersFromParams(convertToParamMap(c.queryParams)));

      expect(filters).toEqual([
        { ...DEFAULT_FILTERS, unassigned: true },
        { ...DEFAULT_FILTERS, priority: 'Alta', open: true },
        { ...DEFAULT_FILTERS, pendingClassification: true },
        { ...DEFAULT_FILTERS, view: 'FINISHED', pendingReview: true },
      ]);
    });

    it('sin datos no inventa ceros', () => {
      const cards = toActionCards(null);

      expect(cards.map((c) => c.value)).toEqual(['—', '—', '—', '—']);
      expect(cards.map((c) => c.helper)).toEqual(Array(4).fill('Sin datos'));
    });
  });

  describe('attentionText', () => {
    const item = (reason: AttentionItemApiResponse['reason'], waitingHours: number): AttentionItemApiResponse => ({
      id: 1,
      code: 'INC-0001',
      title: 'Prueba',
      priority: 'HIGH',
      reason,
      waitingHours,
    });

    it('compone el motivo con las horas de espera', () => {
      expect(attentionText(item('PENDING_CLASSIFICATION', 1))).toBe('Sin clasificar');
      expect(attentionText(item('UNASSIGNED', 5))).toBe('Sin asignar · 5 h');
      expect(attentionText(item('NOT_STARTED', 3))).toBe('Sin iniciar · 3 h');
    });
  });

  describe('barWidths', () => {
    it('escala cada valor respecto al mayor, que ocupa el ancho completo', () => {
      expect(barWidths([2, 5, 3])).toEqual([40, 100, 60]);
    });

    it('con todo en cero las barras quedan vacías, sin dividir por cero', () => {
      expect(barWidths([0, 0])).toEqual([0, 0]);
      expect(barWidths([])).toEqual([]);
    });
  });

  describe('toPriorityBars', () => {
    it('ordena Alta, Media y Baja y conserva las que tienen cero', () => {
      const bars = toPriorityBars({ LOW: 3, HIGH: 2, MEDIUM: 5 });

      expect(bars.map((b) => [b.label, b.value, b.width])).toEqual([
        ['Alta', 2, 40],
        ['Media', 5, 100],
        ['Baja', 3, 60],
      ]);
      expect(toPriorityBars({ HIGH: 0 }).map((b) => b.value)).toEqual([0, 0, 0]);
    });
  });
});
