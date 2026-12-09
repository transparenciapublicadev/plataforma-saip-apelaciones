import { spawn } from 'node:child_process';
import { readFile } from 'node:fs/promises';
import path from 'node:path';

export default async function globalTeardown(): Promise<void> {
  const archivo = path.resolve(import.meta.dirname, '.runtime/entorno.json');
  let entorno: { backendPid?: number; pgData?: string };
  try {
    entorno = JSON.parse(await readFile(archivo, 'utf8')) as { backendPid?: number; pgData?: string };
  } catch {
    return;
  }
  if (entorno.backendPid) {
    await new Promise<void>((resolve) => {
      const proceso = spawn('taskkill', ['/PID', String(entorno.backendPid), '/T', '/F'], { stdio: 'ignore' });
      proceso.on('exit', () => resolve());
    });
  }
  if (entorno.pgData && entorno.pgData.includes('yaiku-e2e-pg')) {
    await new Promise<void>((resolve) => {
      const proceso = spawn(
        'C:\\Program Files\\PostgreSQL\\19\\bin\\pg_ctl.exe',
        ['-D', entorno.pgData!, '-m', 'fast', 'stop'],
        { stdio: 'ignore' }
      );
      proceso.on('exit', () => resolve());
    });
  }
}
