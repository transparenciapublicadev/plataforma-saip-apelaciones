import { spawn } from 'node:child_process';
import { readFile } from 'node:fs/promises';
import path from 'node:path';
import { ejecutablePg, esDirectorioPgE2e, resolverPgBin } from './src/support/postgres-local';

export default async function globalTeardown(): Promise<void> {
  const archivo = path.resolve(import.meta.dirname, '.runtime/entorno.json');
  let entorno: { backendPid?: number; pgData?: string; pgBin?: string };
  try {
    entorno = JSON.parse(await readFile(archivo, 'utf8')) as { backendPid?: number; pgData?: string; pgBin?: string };
  } catch {
    return;
  }
  if (entorno.backendPid) {
    await new Promise<void>((resolve) => {
      const proceso = spawn('taskkill', ['/PID', String(entorno.backendPid), '/T', '/F'], { stdio: 'ignore' });
      proceso.on('exit', () => resolve());
    });
  }
  if (esDirectorioPgE2e(entorno.pgData)) {
    const pgCtl = ejecutablePg(entorno.pgBin ?? resolverPgBin(), 'pg_ctl');
    await new Promise<void>((resolve) => {
      const proceso = spawn(
        pgCtl,
        ['-D', entorno.pgData!, '-m', 'fast', 'stop'],
        { stdio: 'ignore' }
      );
      proceso.on('exit', () => resolve());
    });
  }
}
