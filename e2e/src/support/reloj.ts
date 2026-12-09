import { readFile } from 'node:fs/promises';
import path from 'node:path';

export interface EntornoE2e {
  apiUrl: string;
  tokenReloj: string;
  backendPid: number;
  pgData: string;
}

const archivo = path.resolve(import.meta.dirname, '../../.runtime/entorno.json');

export async function leerEntorno(): Promise<EntornoE2e> {
  return JSON.parse(await readFile(archivo, 'utf8')) as EntornoE2e;
}

/**
 * Mueve el Clock de Spring de esta corrida. PlazoCalculadorService.hoy() lo sigue.
 * Las llamadas directas a LocalDate.now() del dominio no pasan por este reloj;
 * esta fase no las reescribe.
 */
export async function fijarReloj(fecha: string): Promise<void> {
  await llamar('PUT', { fecha });
}

export async function soltarReloj(): Promise<void> {
  await llamar('DELETE');
}

async function llamar(method: 'PUT' | 'DELETE', cuerpo?: { fecha: string }): Promise<void> {
  const entorno = await leerEntorno();
  const respuesta = await fetch(`${entorno.apiUrl}/e2e/reloj`, {
    method,
    headers: {
      'Content-Type': 'application/json',
      'X-Yaiku-E2e': entorno.tokenReloj
    },
    body: cuerpo ? JSON.stringify(cuerpo) : undefined
  });
  if (!respuesta.ok) {
    throw new Error(`El reloj e2e respondió ${respuesta.status}`);
  }
}
