import { describe, expect, it } from 'vitest';
import { plazoAtencionSAIP, recepcionEfectiva, sumarHabiles } from './calendario.model';

describe('plazoAtencionSAIP', () => {
  it('toma la subsanación del sábado 5/12/2026 como el lunes 7 y el día 1 el jueves 10', () => {
    const estado = plazoAtencionSAIP({
      fechaPresentacion: '2026-10-01',
      precision: { respuesta: 'Texto de subsanación', fechaRespuesta: '2026-12-05' },
    }, undefined, '2026-12-05');

    expect(recepcionEfectiva('2026-12-05')).toBe('2026-12-07');
    expect(sumarHabiles('2026-12-07', 1)).toBe('2026-12-10');
    expect(estado.inicio).toBe('2026-12-07');
    expect(estado.limite).toBe(sumarHabiles('2026-12-07', 10));
  });
});
