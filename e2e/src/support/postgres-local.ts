import { mkdir, readFile, writeFile } from 'node:fs/promises';
import os from 'node:os';
import path from 'node:path';

export function resolverPgBin(
  env: NodeJS.ProcessEnv = process.env,
  homeDir: string = os.homedir()
): string {
  const configurado = env.YAIKU_PG_BIN?.trim();
  if (configurado) return configurado;
  const localAppData = env.LOCALAPPDATA?.trim();
  const base = localAppData || homeDir;
  return path.join(base, 'yaiku-pg18', 'pgsql', 'bin');
}

export function resolverPgData(
  env: NodeJS.ProcessEnv = process.env,
  homeDir: string = os.homedir()
): string {
  const configurado = env.YAIKU_E2E_PG_DATA?.trim();
  if (configurado) return configurado;
  const localAppData = env.LOCALAPPDATA?.trim();
  const base = localAppData || homeDir;
  return path.join(base, 'yaiku-e2e-pg18');
}

export function ejecutablePg(pgBin: string, nombre: string, platform: NodeJS.Platform = process.platform): string {
  return path.join(pgBin, platform === 'win32' ? `${nombre}.exe` : nombre);
}

export function esDirectorioPgE2e(ruta: string | undefined): boolean {
  if (!ruta || ruta.trim() === '') return false;
  return path.basename(ruta).startsWith('yaiku-e2e-pg');
}

export async function registrarMotorEnSello(selloRuta: string, motor: string): Promise<void> {
  const texto = motor.trim();
  if (texto === '') {
    throw new Error('No se obtuvo la versión del motor PostgreSQL desde SELECT version()');
  }
  let actual: Record<string, unknown> = {};
  try {
    const contenido = await readFile(selloRuta, 'utf8');
    const parseado = JSON.parse(contenido);
    if (parseado && typeof parseado === 'object' && !Array.isArray(parseado)) {
      actual = parseado as Record<string, unknown>;
    }
  } catch {
    actual = {};
  }
  actual.baseDeDatos = { motor: texto };
  await mkdir(path.dirname(selloRuta), { recursive: true });
  await writeFile(selloRuta, `${JSON.stringify(actual, null, 2)}\n`, 'utf8');
}
