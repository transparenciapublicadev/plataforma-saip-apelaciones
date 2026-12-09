import { test, expect } from '@playwright/test';
import { claveE2e } from '../support/clave';
import { cuentasE2e } from '../support/cuentas';
import { medir } from '../support/tiempo';

test.describe('humo de acceso por rol', () => {
  for (const cuenta of cuentasE2e) {
    test(`login ${cuenta.rol}`, async ({ page }, info) => {
      await page.goto(cuenta.ruta);
      await page.locator('#login-email').fill(cuenta.email);
      await page.locator('#login-password').fill(claveE2e());
      await medir(info, `login ${cuenta.rol}`, async () => {
        await page.getByRole('button', { name: 'Iniciar sesión' }).click();
        await expect(page).toHaveURL(cuenta.destino);
        await expect(page.getByRole('heading', { level: 1 })).toContainText(cuenta.titulo);
      });
      const sesion = await page.evaluate(() => localStorage.getItem('usuario'));
      expect(sesion).toBeTruthy();
      const guardada = JSON.parse(sesion!) as { email: string; tipoUsuario: string; token?: string };
      expect(guardada.email).toBe(cuenta.email);
      expect(guardada.tipoUsuario).toBe(cuenta.tipo);
      expect(guardada.token?.length ?? 0).toBeGreaterThan(20);
      await page.goto('about:blank');
    });
  }
});
