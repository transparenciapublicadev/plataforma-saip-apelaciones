import { test, expect } from '@playwright/test';
import { leerEntorno } from '../support/reloj';

test.describe('reloj de la corrida', () => {
  test.skip(({ browserName, isMobile }) => browserName !== 'chromium' || Boolean(isMobile), 'Un solo cliente mueve el reloj del proceso');

  test('se fija en una fecha y vuelve al sistema', async ({ request }) => {
    const entorno = await leerEntorno();
    const encabezado = { 'X-Yaiku-E2e': entorno.tokenReloj };
    const fijar = await request.put(`${entorno.apiUrl}/e2e/reloj`, {
      headers: encabezado,
      data: { fecha: '2026-12-18' }
    });
    expect(fijar.ok()).toBeTruthy();
    expect(await fijar.json()).toMatchObject({ fijado: true, fecha: '2026-12-18', zona: 'America/Lima' });

    const ajeno = await request.put(`${entorno.apiUrl}/e2e/reloj`, {
      headers: { 'X-Yaiku-E2e': 'token-que-no-es-el-de-esta-corrida' },
      data: { fecha: '2026-01-01' }
    });
    expect(ajeno.status()).toBe(401);
    const sigue = await request.get(`${entorno.apiUrl}/e2e/reloj`, { headers: encabezado });
    expect(await sigue.json()).toMatchObject({ fijado: true, fecha: '2026-12-18' });

    const soltar = await request.delete(`${entorno.apiUrl}/e2e/reloj`, { headers: encabezado });
    expect(soltar.ok()).toBeTruthy();
    expect(await soltar.json()).toMatchObject({ fijado: false });
  });
});
