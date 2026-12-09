import assert from 'node:assert/strict';
import { describe, it } from 'node:test';
import { exigirClave } from '../src/support/clave.ts';

describe('exigirClave', () => {
  it('exige E2E_PASSWORD y no acepta un valor vacío', () => {
    assert.throws(() => exigirClave(undefined), /Falta E2E_PASSWORD/);
    assert.throws(() => exigirClave('   '), /Falta E2E_PASSWORD/);
  });

  it('devuelve la contraseña que llegó por el entorno', () => {
    assert.equal(exigirClave('clave-de-la-corrida'), 'clave-de-la-corrida');
  });
});
