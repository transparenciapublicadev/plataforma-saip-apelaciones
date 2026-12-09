import type { TestInfo } from '@playwright/test';

/** Duración de una acción. No es la medición de los objetivos de la tesis. */
export async function medir(
  info: TestInfo,
  nombre: string,
  accion: () => Promise<void>
): Promise<number> {
  const inicio = performance.now();
  await accion();
  const ms = Math.round(performance.now() - inicio);
  info.annotations.push({ type: 'tiempo-ms', description: `${nombre}: ${ms}` });
  return ms;
}
