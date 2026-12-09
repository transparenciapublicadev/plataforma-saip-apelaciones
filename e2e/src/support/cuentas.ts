/** Cuentas de la base desechable. No son cuentas del entorno de trabajo. La contraseña llega por E2E_PASSWORD. */

export type RolE2e = 'titular' | 'otro' | 'origen' | 'destino' | 'tercera' | 'ttaip' | 'administrador';

export interface CuentaE2e {
  rol: RolE2e;
  email: string;
  tipo: 'CIUDADANO' | 'FUNCIONARIO' | 'TTAIP' | 'ADMINISTRADOR';
  nombre: string;
  ruta: string;
  destino: RegExp;
  titulo: RegExp;
  entidad?: 'MINEDU' | 'MINSA' | 'MININTER';
  dni?: string;
}

export const cuentasE2e: CuentaE2e[] = [
  {
    rol: 'titular',
    email: 'titular@e2e.yaiku.test',
    tipo: 'CIUDADANO',
    nombre: 'Titular E2E',
    dni: '81000001',
    ruta: '/login',
    destino: /\/ciudadano$/,
    titulo: /Titular E2E/
  },
  {
    rol: 'otro',
    email: 'otro@e2e.yaiku.test',
    tipo: 'CIUDADANO',
    nombre: 'Otro ciudadano E2E',
    dni: '81000002',
    ruta: '/login',
    destino: /\/ciudadano$/,
    titulo: /Otro ciudadano E2E/
  },
  {
    rol: 'origen',
    email: 'origen@e2e.yaiku.test',
    tipo: 'FUNCIONARIO',
    nombre: 'Funcionario origen E2E',
    entidad: 'MINEDU',
    ruta: '/acceso-funcionario',
    destino: /\/funcionario$/,
    titulo: /Tu día/
  },
  {
    rol: 'destino',
    email: 'destino@e2e.yaiku.test',
    tipo: 'FUNCIONARIO',
    nombre: 'Funcionario destino E2E',
    entidad: 'MINSA',
    ruta: '/acceso-funcionario',
    destino: /\/funcionario$/,
    titulo: /Tu día/
  },
  {
    rol: 'tercera',
    email: 'tercera@e2e.yaiku.test',
    tipo: 'FUNCIONARIO',
    nombre: 'Funcionario tercera E2E',
    entidad: 'MININTER',
    ruta: '/acceso-funcionario',
    destino: /\/funcionario$/,
    titulo: /Tu día/
  },
  {
    rol: 'ttaip',
    email: 'ttaip@e2e.yaiku.test',
    tipo: 'TTAIP',
    nombre: 'Miembro TTAIP E2E',
    ruta: '/acceso-ttaip',
    destino: /\/ttaip$/,
    titulo: /Transparencia/
  },
  {
    rol: 'administrador',
    email: 'admin@e2e.yaiku.test',
    tipo: 'ADMINISTRADOR',
    nombre: 'Administrador E2E',
    ruta: '/acceso-admin',
    destino: /\/admin$/,
    titulo: /administración/
  }
];
