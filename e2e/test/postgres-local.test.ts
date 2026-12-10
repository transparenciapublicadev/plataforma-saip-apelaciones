import assert from 'node:assert/strict';
import { mkdtemp, readFile, rm, writeFile } from 'node:fs/promises';
import os from 'node:os';
import path from 'node:path';
import { describe, it } from 'node:test';
import {
  ejecutablePg,
  esDirectorioPgE2e,
  registrarMotorEnSello,
  resolverPgBin,
  resolverPgData
} from '../src/support/postgres-local.ts';

describe('postgres-local e2e', () => {
  it('resuelve PG_BIN por defecto desde LOCALAPPDATA sin ruta fija de usuario', () => {
    const bin = resolverPgBin({ LOCALAPPDATA: 'C:\\Users\\ejemplo\\AppData\\Local' }, 'C:\\Users\\ejemplo');
    assert.equal(bin, path.join('C:\\Users\\ejemplo\\AppData\\Local', 'yaiku-pg18', 'pgsql', 'bin'));
    assert.equal(ejecutablePg(bin, 'pg_ctl', 'win32'), path.join(bin, 'pg_ctl.exe'));
  });

  it('permite sobreescribir PG_BIN y PG_DATA por variables de entorno', () => {
    const env = {
      YAIKU_PG_BIN: 'D:\\bin\\pg18\\bin',
      YAIKU_E2E_PG_DATA: 'D:\\datos\\yaiku-e2e-pg18'
    };
    assert.equal(resolverPgBin(env, 'C:\\Users\\ejemplo'), 'D:\\bin\\pg18\\bin');
    assert.equal(resolverPgData(env, 'C:\\Users\\ejemplo'), 'D:\\datos\\yaiku-e2e-pg18');
  });

  it('ubica PG_DATA por defecto en LOCALAPPDATA fuera de TEMP y valida prefijo seguro para teardown', () => {
    const data = resolverPgData(
      { LOCALAPPDATA: 'C:\\Users\\ejemplo\\AppData\\Local', TEMP: 'C:\\Users\\ejemplo\\AppData\\Local\\Temp' },
      'C:\\Users\\ejemplo'
    );
    assert.equal(data, path.join('C:\\Users\\ejemplo\\AppData\\Local', 'yaiku-e2e-pg18'));
    assert.equal(esDirectorioPgE2e(data), true);
    assert.equal(esDirectorioPgE2e('C:\\Program Files\\PostgreSQL\\19\\data'), false);
    assert.equal(esDirectorioPgE2e(undefined), false);
  });

  it('escribe baseDeDatos.motor en sello.json conservando otros campos y sin fijar produccion ni paridad', async () => {
    const dir = await mkdtemp(path.join(os.tmpdir(), 'yaiku-sello-test-'));
    const sello = path.join(dir, 'evidencia', 'sello.json');
    try {
      await registrarMotorEnSello(sello, 'PostgreSQL 18.6 on x86_64-windows, compiled by msvc-19.44.35229, 64-bit');
      const inicial = JSON.parse(await readFile(sello, 'utf8'));
      assert.deepEqual(inicial, {
        baseDeDatos: {
          motor: 'PostgreSQL 18.6 on x86_64-windows, compiled by msvc-19.44.35229, 64-bit'
        }
      });

      await writeFile(sello, JSON.stringify({ fecha: '2026-12-09', navegadores: ['chromium'] }), 'utf8');
      await registrarMotorEnSello(sello, 'PostgreSQL 18.6 on x86_64-windows');
      const actualizado = JSON.parse(await readFile(sello, 'utf8'));
      assert.deepEqual(actualizado, {
        fecha: '2026-12-09',
        navegadores: ['chromium'],
        baseDeDatos: { motor: 'PostgreSQL 18.6 on x86_64-windows' }
      });

      await assert.rejects(() => registrarMotorEnSello(sello, '   '), /SELECT version/);
    } finally {
      await rm(dir, { recursive: true, force: true });
    }
  });
});
