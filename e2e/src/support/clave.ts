import { existsSync, readFileSync } from 'node:fs';
import path from 'node:path';

const MENSAJE = 'Falta E2E_PASSWORD. Copia e2e/.env.example a e2e/.env y define la contraseña de las cuentas de prueba.';

export function exigirClave(valor: string | undefined): string {
  if (valor == null || valor.trim() === '') {
    throw new Error(MENSAJE);
  }
  return valor;
}

export function cargarEnvLocal(directorio = path.resolve(import.meta.dirname, '../..')): void {
  const archivo = path.join(directorio, '.env');
  if (!existsSync(archivo)) {
    return;
  }
  const texto = readFileSync(archivo, 'utf8');
  for (const linea of texto.split(/\r?\n/)) {
    const limpia = linea.trim();
    if (!limpia || limpia.startsWith('#')) {
      continue;
    }
    const igual = limpia.indexOf('=');
    if (igual <= 0) {
      continue;
    }
    const clave = limpia.slice(0, igual).trim();
    let valor = limpia.slice(igual + 1).trim();
    if ((valor.startsWith('"') && valor.endsWith('"')) || (valor.startsWith("'") && valor.endsWith("'"))) {
      valor = valor.slice(1, -1);
    }
    if (process.env[clave] == null || process.env[clave] === '') {
      process.env[clave] = valor;
    }
  }
}

export function claveE2e(): string {
  cargarEnvLocal();
  return exigirClave(process.env.E2E_PASSWORD);
}
