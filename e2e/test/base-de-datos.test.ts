import assert from 'node:assert/strict';
import { describe, it } from 'node:test';
import { exigirBaseLocalDePrueba } from '../src/support/base-de-datos.ts';

const ACEPTADA = 'jdbc:postgresql://127.0.0.1:55434/yaiku_e2e_local';

describe('exigirBaseLocalDePrueba', () => {
  it('acepta la base desechable local', () => {
    assert.doesNotThrow(() => exigirBaseLocalDePrueba(ACEPTADA));
    assert.doesNotThrow(() => exigirBaseLocalDePrueba('postgresql://localhost:55434/yaiku_e2e_local'));
  });

  it('rechaza desarrollo, Azure y un host que no es local', () => {
    const rechazadas = [
      'jdbc:postgresql://127.0.0.1:5432/yaiku_e2e_local',
      'jdbc:postgresql://127.0.0.1:55434/saip_db',
      'jdbc:postgresql://yaiku.postgres.database.azure.com:5432/yaiku',
      'postgresql://db.proyecto.supabase.co:5432/postgres',
      'jdbc:postgresql://10.0.0.8:55434/yaiku_e2e_local',
      'jdbc:postgresql://127.0.0.1/yaiku_e2e_local',
      ''
    ];
    for (const url of rechazadas) {
      assert.throws(() => exigirBaseLocalDePrueba(url), /localhost para pruebas/);
    }
  });
});
