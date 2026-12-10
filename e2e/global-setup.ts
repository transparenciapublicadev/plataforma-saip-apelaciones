import { spawn } from 'node:child_process';
import { randomBytes } from 'node:crypto';
import { createWriteStream } from 'node:fs';
import { mkdir, writeFile, access } from 'node:fs/promises';
import path from 'node:path';
import { Client } from 'pg';
import bcrypt from 'bcryptjs';
import { exigirBaseLocalDePrueba } from './src/support/base-de-datos';
import { claveE2e } from './src/support/clave';
import { cuentasE2e } from './src/support/cuentas';
import { ejecutablePg, registrarMotorEnSello, resolverPgBin, resolverPgData } from './src/support/postgres-local';

const PG_BIN = resolverPgBin();
const PUERTO = 55434;
const DATA = resolverPgData();
const BASE = 'yaiku_e2e_local';
const USUARIO = 'yaiku_e2e';
const API = 'http://127.0.0.1:18080';
const runtime = path.resolve(import.meta.dirname, '.runtime');
const selloRuta = path.resolve(import.meta.dirname, 'evidencia', 'sello.json');

function ejecutable(nombre: string): string {
  return ejecutablePg(PG_BIN, nombre);
}

function ejecutar(comando: string, args: string[]): Promise<void> {
  return new Promise((resolve, reject) => {
    const proceso = spawn(comando, args, { stdio: 'inherit' });
    proceso.on('exit', (codigo) => {
      if (codigo === 0) resolve();
      else reject(new Error(`${path.basename(comando)} terminó con código ${codigo}`));
    });
  });
}

async function postgresResponde(): Promise<boolean> {
  return new Promise((resolve) => {
    const proceso = spawn(ejecutable('pg_isready'), ['-h', '127.0.0.1', '-p', String(PUERTO)], { stdio: 'ignore' });
    proceso.on('exit', (codigo) => resolve(codigo === 0));
  });
}

async function prepararPostgres(): Promise<string> {
  await mkdir(runtime, { recursive: true });
  try {
    await access(path.join(DATA, 'PG_VERSION'));
  } catch {
    await ejecutar(ejecutable('initdb'), [
      '-D', DATA,
      '--username', USUARIO,
      '--auth', 'trust',
      '--encoding', 'UTF8',
      '--locale', 'C'
    ]);
  }
  if (!(await postgresResponde())) {
    await ejecutar(ejecutable('pg_ctl'), [
      '-D', DATA,
      '-l', path.join(runtime, 'postgres.log'),
      '-w',
      'start',
      '-o', `-p ${PUERTO} -h 127.0.0.1`
    ]);
  }
  const admin = new Client({ host: '127.0.0.1', port: PUERTO, user: USUARIO, database: 'postgres' });
  await admin.connect();
  try {
    const versionRes = await admin.query<{ version: string }>('SELECT version()');
    const motor = versionRes.rows[0]?.version?.trim() ?? '';
    const existente = await admin.query('SELECT 1 FROM pg_database WHERE datname = $1', [BASE]);
    if (existente.rowCount === 0) {
      await admin.query(`CREATE DATABASE ${BASE}`);
    }
    return motor;
  } finally {
    await admin.end();
  }
}

async function arrancarBackend(token: string): Promise<number> {
  const bitacora = createWriteStream(path.join(runtime, 'backend.log'));
  const proceso = spawn('cmd.exe', ['/c', 'mvnw.cmd', 'spring-boot:run'], {
    cwd: path.resolve(import.meta.dirname, '../backend'),
    env: {
      ...process.env,
      DB_URL: `jdbc:postgresql://127.0.0.1:${PUERTO}/${BASE}`,
      DB_USERNAME: USUARIO,
      DB_PASSWORD: '',
      SPRING_PROFILES_ACTIVE: 'e2e',
      APP_E2E_TOKEN: token,
      SERVER_PORT: '18080',
      APP_STORAGE_LOCAL_BASE_PATH: path.join(runtime, 'storage'),
      CORS_ALLOWED_ORIGIN_PATTERNS: 'http://127.0.0.1:14200,http://localhost:14200'
    },
    stdio: ['ignore', 'pipe', 'pipe']
  });
  proceso.stdout?.pipe(bitacora);
  proceso.stderr?.pipe(bitacora);
  proceso.on('error', (error) => bitacora.write(`\nno arrancó: ${error.message}\n`));
  const retener = globalThis as unknown as { backendE2e?: typeof proceso; bitacoraE2e?: typeof bitacora };
  retener.backendE2e = proceso;
  retener.bitacoraE2e = bitacora;
  if (!proceso.pid) throw new Error('No arrancó el backend de e2e');
  return proceso.pid;
}

async function esperarApi(): Promise<void> {
  const limite = Date.now() + 360_000;
  let ultimo = 'sin respuesta';
  while (Date.now() < limite) {
    try {
      const respuesta = await fetch(`${API}/v3/api-docs`);
      if (respuesta.ok) return;
      ultimo = String(respuesta.status);
    } catch (error) {
      ultimo = error instanceof Error ? error.message : 'error de red';
    }
    await new Promise((resolver) => setTimeout(resolver, 2000));
  }
  throw new Error(`El backend e2e no respondió: ${ultimo}`);
}

async function sembrar(clave: string): Promise<void> {
  const hash = bcrypt.hashSync(clave, 12);
  const cliente = new Client({ host: '127.0.0.1', port: PUERTO, user: USUARIO, database: BASE });
  await cliente.connect();
  try {
    await cliente.query('BEGIN');
    const borrados = [
      'ciudadanos',
      'funcionarios',
      'miembros_ttaip',
      'administradores'
    ];
    for (const tabla of borrados) {
      await cliente.query(
        `DELETE FROM ${tabla} WHERE id_usuario IN (SELECT id_usuario FROM usuarios WHERE email LIKE '%@e2e.yaiku.test')`
      );
    }
    await cliente.query(`DELETE FROM usuarios WHERE email LIKE '%@e2e.yaiku.test'`);
    for (const cuenta of cuentasE2e) {
      const insertado = await cliente.query(
        `INSERT INTO usuarios (email, password, tipo_usuario, activo)
         VALUES ($1, $2, $3, TRUE) RETURNING id_usuario`,
        [cuenta.email, hash, cuenta.tipo]
      );
      const id = insertado.rows[0].id_usuario as number;
      if (cuenta.tipo === 'CIUDADANO') {
        await cliente.query(
          `INSERT INTO ciudadanos (id_usuario, dni, nombre_completo, tipo_persona) VALUES ($1, $2, $3, 'NATURAL')`,
          [id, cuenta.dni, cuenta.nombre]
        );
      } else if (cuenta.tipo === 'FUNCIONARIO') {
        const entidad = await cliente.query(
          `INSERT INTO funcionarios (id_usuario, nombre_completo, cargo, area, id_entidad)
           SELECT $1, $2, 'Especialista de acceso', 'Oficina de acceso', id_entidad
           FROM entidades WHERE acronimo = $3`,
          [id, cuenta.nombre, cuenta.entidad]
        );
        if (entidad.rowCount !== 1) {
          throw new Error(`No está la entidad ${cuenta.entidad} para la cuenta e2e`);
        }
      } else if (cuenta.tipo === 'TTAIP') {
        await cliente.query(
          `INSERT INTO miembros_ttaip (id_usuario, nombre_completo, cargo, sala, periodo_inicio, periodo_fin, presidente_tribunal)
           VALUES ($1, $2, 'Vocal', 'PRIMERA SALA', DATE '2026-01-01', DATE '2027-12-31', FALSE)`,
          [id, cuenta.nombre]
        );
      } else {
        await cliente.query(
          `INSERT INTO administradores (id_usuario, nombre_completo, rol, permisos)
           VALUES ($1, $2, 'SUPER_ADMIN', 'USUARIOS,ENTIDADES,REPORTES,CONFIGURACION')`,
          [id, cuenta.nombre]
        );
      }
    }
    await cliente.query('COMMIT');
  } catch (error) {
    await cliente.query('ROLLBACK');
    throw error;
  } finally {
    await cliente.end();
  }
}

async function comprobarLogin(clave: string): Promise<void> {
  const titular = cuentasE2e[0];
  const respuesta = await fetch(`${API}/api/auth/login`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ identificador: titular.email, password: clave })
  });
  if (!respuesta.ok) {
    throw new Error(`El login de semilla respondió ${respuesta.status}`);
  }
  const cuerpo = await respuesta.json() as { tipoUsuario?: string; token?: string };
  if (cuerpo.tipoUsuario !== 'CIUDADANO' || !cuerpo.token) {
    throw new Error('El login de semilla no devolvió la sesión del titular');
  }
}

async function detener(pid: number | undefined): Promise<void> {
  if (pid) {
    await new Promise<void>((resolve) => {
      const proceso = spawn('taskkill', ['/PID', String(pid), '/T', '/F'], { stdio: 'ignore' });
      proceso.on('exit', () => resolve());
    });
  }
  if (await postgresResponde()) {
    await ejecutar(ejecutable('pg_ctl'), ['-D', DATA, '-m', 'fast', 'stop']).catch(() => undefined);
  }
}

export default async function globalSetup(): Promise<void> {
  const url = `jdbc:postgresql://127.0.0.1:${PUERTO}/${BASE}`;
  exigirBaseLocalDePrueba(url);
  if (process.env.DB_URL) {
    exigirBaseLocalDePrueba(process.env.DB_URL);
  }
  const clave = claveE2e();
  const token = randomBytes(24).toString('hex');
  let pid: number | undefined;
  try {
    const motor = await prepararPostgres();
    await registrarMotorEnSello(selloRuta, motor);
    pid = await arrancarBackend(token);
    await esperarApi();
    await sembrar(clave);
    await comprobarLogin(clave);
    await writeFile(path.join(runtime, 'entorno.json'), JSON.stringify({
      apiUrl: `${API}/api`,
      tokenReloj: token,
      backendPid: pid,
      pgData: DATA,
      pgBin: PG_BIN
    }));
  } catch (error) {
    await detener(pid);
    throw error;
  }
}
