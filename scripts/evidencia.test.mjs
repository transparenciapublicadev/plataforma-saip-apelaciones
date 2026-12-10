import assert from 'node:assert/strict';
import { describe, it } from 'node:test';
import {
  calcularParidadMotor,
  consultarProduccionAzure,
  extraerVersionPostgres,
  leerBaseDeDatosLocal,
  markdown,
  resolverBaseDeDatos
} from './evidencia.mjs';

describe('evidencia baseDeDatos y paridad', () => {
  it('extrae version mayor.menor desde SELECT version()', () => {
    assert.equal(
      extraerVersionPostgres('PostgreSQL 18.6 on x86_64-windows, compiled by msvc-19.44.35230, 64-bit'),
      '18.6'
    );
    assert.equal(extraerVersionPostgres('PostgreSQL 19.0 on x86_64-windows'), '19.0');
    assert.equal(extraerVersionPostgres(''), null);
  });

  it('usa pendiente de corrida si sello.json no trae baseDeDatos', () => {
    assert.deepEqual(leerBaseDeDatosLocal(null), {
      motor: 'pendiente de corrida',
      version: null
    });
  });

  it('ignora produccion y paridad escritos a mano en sello.json y calcula desde la consulta viva', () => {
    const sello = {
      baseDeDatos: {
        motor: 'PostgreSQL 18.6 on x86_64-windows, compiled by msvc-19.44.35230, 64-bit',
        produccion: 'FALSO ESCRITO A MANO',
        paridad: 'coincide'
      }
    };
    const resultado = resolverBaseDeDatos(sello, () => ({
      texto: 'PostgreSQL 18.7 (Azure Flexible Server: yaiku-pg, Brazil South, estado Ready)',
      version: '18.7'
    }));
    assert.equal(resultado.version, '18.6');
    assert.equal(resultado.produccion, 'PostgreSQL 18.7 (Azure Flexible Server: yaiku-pg, Brazil South, estado Ready)');
    assert.equal(resultado.paridad, 'difiere en versión menor (local 18.6 vs producción 18.7)');
  });

  it('calcula coincidencia, diferencia menor, diferencia mayor y sin verificar', () => {
    assert.equal(calcularParidadMotor('18.6', '18.6'), 'coincide (18.6 == 18.6)');
    assert.equal(calcularParidadMotor('18.6', '18.7'), 'difiere en versión menor (local 18.6 vs producción 18.7)');
    assert.equal(calcularParidadMotor('19.0', '18.6'), 'difiere en versión mayor (local 19.0 vs producción 18.6)');
    assert.equal(calcularParidadMotor('18.6', '18'), 'misma versión mayor (local 18.6 vs producción 18; menor sin verificar)');
    assert.equal(calcularParidadMotor('18.6', null), 'sin verificar');
    assert.equal(calcularParidadMotor(null, '18.6'), 'sin verificar');
  });

  it('incluye motor local, produccion y paridad en el informe markdown', () => {
    const texto = markdown({
      fecha: '2026-12-09',
      git: 'abc1234',
      navegadores: ['chromium'],
      baseDeDatos: {
        motor: 'PostgreSQL 18.6 on x86_64-windows',
        produccion: 'sin verificar',
        paridad: 'sin verificar'
      },
      funcional: { nota: 'Nota', texto: '0/55', filas: [] },
      tiempos: { nota: 'pendiente', porcentaje: null },
      tareas: null,
      surefire: { presente: false },
      cobertura: { presente: false },
      allure: 0
    });
    assert.match(texto, /- Base de datos \(evidencia\): PostgreSQL 18\.6 on x86_64-windows/);
    assert.match(texto, /- Base de datos \(producción\): sin verificar/);
    assert.match(texto, /- Paridad de motor: sin verificar/);
  });

  it('rechaza nombres maliciosos de grupo o servidor sin ejecutar ningun comando', () => {
    const maliciosos = ['rg;calc', 'a&b', 'x y'];
    let ejecuciones = 0;
    const espia = () => {
      ejecuciones += 1;
      throw new Error('No debio ejecutar ningun comando');
    };
    for (const valor of maliciosos) {
      assert.deepEqual(
        consultarProduccionAzure(valor, 'yaiku-pg', espia),
        { texto: 'sin verificar', version: null }
      );
      assert.deepEqual(
        consultarProduccionAzure('rg-yaiku', valor, espia),
        { texto: 'sin verificar', version: null }
      );
    }
    assert.equal(ejecuciones, 0);
  });
});
