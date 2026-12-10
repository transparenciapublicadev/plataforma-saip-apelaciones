import { execFileSync } from 'node:child_process';
import { existsSync, mkdirSync, readdirSync, readFileSync, writeFileSync } from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const raiz = path.resolve(import.meta.dirname, '..');
const selloRuta = path.join(raiz, 'e2e', 'evidencia', 'sello.json');
const requisitosRuta = path.join(raiz, 'e2e', 'evidencia', 'requisitos.json');
const tiemposRuta = path.join(raiz, 'e2e', 'evidencia', 'tiempos.csv');
const tareasRuta = path.join(raiz, 'e2e', 'evidencia', 'tareas.json');
const directoriosAllure = [
  path.join(raiz, 'e2e', 'allure-results'),
  path.join(raiz, 'backend', 'target', 'allure-results'),
  path.join(raiz, 'frontend', 'allure-results')
];
const salida = path.join(raiz, 'docs', 'evidencia');
const AZURE_PG_RG_DEFECTO = 'rg-yaiku';
const AZURE_PG_NOMBRE_DEFECTO = 'yaiku-pg';
const NOMBRE_AZURE_VALIDO = /^[a-zA-Z0-9._-]+$/;

export function generarInforme() {
  const sello = leerJson(selloRuta);
  const fecha = typeof sello?.fecha === 'string' && sello.fecha.trim() !== ''
    ? sello.fecha.trim()
    : 'pendiente de sello de corrida';
  const navegadores = Array.isArray(sello?.navegadores) && sello.navegadores.length > 0
    ? sello.navegadores.map(String)
    : ['pendiente de corrida'];
  const git = typeof sello?.git === 'string' && sello.git.trim() !== ''
    ? sello.git.trim()
    : revisionGit();

  const resultados = leerAllure(directoriosAllure);
  const requisitos = leerJson(requisitosRuta);
  const surefire = leerSurefire(path.join(raiz, 'backend', 'target', 'surefire-reports'));
  const cobertura = leerJacoco(path.join(raiz, 'backend', 'target', 'site', 'jacoco', 'jacoco.xml'));
  const tiempos = leerTiempos(tiemposRuta);
  const tareas = leerJson(tareasRuta);
  const funcional = unirRequisitos(requisitos, resultados);
  const baseDeDatos = resolverBaseDeDatos(sello);

  const informe = {
    fecha,
    git,
    navegadores,
    baseDeDatos,
    funcional,
    tiempos,
    tareas,
    surefire,
    cobertura,
    allure: resultados.length
  };

  mkdirSync(salida, { recursive: true });
  writeFileSync(path.join(salida, 'informe-evidencia.md'), markdown(informe), 'utf8');
  writeFileSync(path.join(salida, 'informe-evidencia.html'), html(informe), 'utf8');
  generarAllure(directoriosAllure.filter((dir) => existsSync(dir)));
  return informe;
}

export function extraerVersionPostgres(texto) {
  if (typeof texto !== 'string') return null;
  const match = texto.match(/\bPostgreSQL\s+(\d+(?:\.\d+)?)/i) ?? texto.match(/^\s*(\d+(?:\.\d+)?)\s*$/);
  return match ? match[1] : null;
}

export function leerBaseDeDatosLocal(sello) {
  const bd = sello?.baseDeDatos;
  const motor = typeof bd?.motor === 'string' && bd.motor.trim() !== ''
    ? bd.motor.trim()
    : null;
  const versionExplicita = typeof bd?.version === 'string' && bd.version.trim() !== ''
    ? extraerVersionPostgres(bd.version.trim())
    : null;
  const version = versionExplicita ?? extraerVersionPostgres(motor);
  return {
    motor: motor ?? 'pendiente de corrida',
    version
  };
}

function ejecutarConsultaAzure(args) {
  const comando = process.platform === 'win32' ? 'cmd.exe' : 'az';
  const argv = process.platform === 'win32' ? ['/d', '/s', '/c', 'az.cmd', ...args] : args;
  return execFileSync(comando, argv, {
    cwd: raiz,
    encoding: 'utf8',
    timeout: 45_000,
    stdio: ['ignore', 'pipe', 'ignore']
  });
}

export function consultarProduccionAzure(
  grupo = (process.env.YAIKU_AZURE_PG_RG?.trim() || AZURE_PG_RG_DEFECTO),
  servidor = (process.env.YAIKU_AZURE_PG_NAME?.trim() || AZURE_PG_NOMBRE_DEFECTO),
  ejecutor = ejecutarConsultaAzure
) {
  if (!NOMBRE_AZURE_VALIDO.test(grupo) || !NOMBRE_AZURE_VALIDO.test(servidor)) {
    return { texto: 'sin verificar', version: null };
  }
  const args = [
    'postgres', 'flexible-server', 'show',
    '--resource-group', grupo,
    '--name', servidor,
    '-o', 'json'
  ];
  try {
    const crudo = ejecutor(args);
    const dato = JSON.parse(crudo);
    const mayor = dato?.version == null ? '' : String(dato.version).trim();
    const menor = dato?.minorVersion == null ? '' : String(dato.minorVersion).trim();
    if (!mayor) return { texto: 'sin verificar', version: null };
    const version = menor ? `${mayor}.${menor}` : mayor;
    const detalles = [dato?.name, dato?.location, dato?.state ? `estado ${dato.state}` : null]
      .filter((parte) => typeof parte === 'string' && parte.trim() !== '');
    const sufijo = detalles.length > 0 ? ` (Azure Flexible Server: ${detalles.join(', ')})` : '';
    return { texto: `PostgreSQL ${version}${sufijo}`, version };
  } catch {
    return { texto: 'sin verificar', version: null };
  }
}

export function calcularParidadMotor(versionLocal, versionProduccion) {
  if (!versionLocal || !versionProduccion) return 'sin verificar';
  const partesLocal = versionLocal.split('.');
  const partesProduccion = versionProduccion.split('.');
  if (partesLocal[0] !== partesProduccion[0]) {
    return `difiere en versión mayor (local ${versionLocal} vs producción ${versionProduccion})`;
  }
  if (partesLocal.length < 2 || partesProduccion.length < 2) {
    return `misma versión mayor (local ${versionLocal} vs producción ${versionProduccion}; menor sin verificar)`;
  }
  if (partesLocal[1] !== partesProduccion[1]) {
    return `difiere en versión menor (local ${versionLocal} vs producción ${versionProduccion})`;
  }
  return `coincide (${versionLocal} == ${versionProduccion})`;
}

export function resolverBaseDeDatos(sello, consultorProduccion = consultarProduccionAzure) {
  const local = leerBaseDeDatosLocal(sello);
  const produccion = consultorProduccion();
  return {
    motor: local.motor,
    version: local.version,
    produccion: produccion.texto,
    versionProduccion: produccion.version,
    paridad: calcularParidadMotor(local.version, produccion.version)
  };
}

function leerJson(ruta) {
  if (!existsSync(ruta)) return null;
  return JSON.parse(readFileSync(ruta, 'utf8'));
}

function revisionGit() {
  try {
    return execFileSync('git', ['rev-parse', 'HEAD'], { cwd: raiz, encoding: 'utf8' }).trim();
  } catch {
    return 'pendiente de sello de corrida';
  }
}

function leerAllure(directorios) {
  const pruebas = [];
  for (const directorio of directorios) {
    if (!existsSync(directorio)) continue;
    for (const nombre of readdirSync(directorio)) {
      if (!nombre.endsWith('-result.json')) continue;
      const archivo = path.join(directorio, nombre);
      const dato = JSON.parse(readFileSync(archivo, 'utf8'));
      const etiquetas = Array.isArray(dato.labels) ? dato.labels : [];
      const rf = etiquetas.find((etiqueta) => etiqueta?.name === 'rf')?.value ?? null;
      const parametros = Array.isArray(dato.parameters) ? dato.parameters : [];
      const clausula = parametros.find((parametro) => parametro?.name === 'clausula')?.value ?? null;
      pruebas.push({
        nombre: String(dato.name ?? nombre),
        estado: String(dato.status ?? 'unknown'),
        rf: rf == null ? null : String(rf),
        clausula: clausula == null ? null : String(clausula),
        origen: path.relative(raiz, archivo)
      });
    }
  }
  return pruebas;
}

function unirRequisitos(lista, pruebas) {
  if (!lista || !Array.isArray(lista.requisitos)) {
    return {
      congelado: false,
      aprobados: 0,
      total: 55,
      texto: '0/55',
      filas: [],
      nota: 'La lista congelada e2e/evidencia/requisitos.json no está. Ningún RF queda aprobado.'
    };
  }
  const filas = lista.requisitos.map((rf) => {
    const id = String(rf.id);
    const clausula = String(rf.clausula ?? '');
    const esperadas = Array.isArray(rf.pruebas) ? rf.pruebas.map(String) : [];
    const halladas = pruebas.filter((prueba) => prueba.rf === id);
    const detalle = esperadas.map((nombre) => {
      const hallada = halladas.find((prueba) => prueba.nombre === nombre);
      if (!hallada) return { nombre, estado: 'sin prueba', clausula: false };
      const afirma = hallada.clausula === clausula && clausula !== '';
      return { nombre, estado: hallada.estado, clausula: afirma };
    });
    const aprobado = esperadas.length > 0
      && detalle.every((prueba) => prueba.estado === 'passed' && prueba.clausula);
    let resultado = 'sin prueba';
    if (esperadas.length === 0) resultado = 'sin prueba';
    else if (detalle.some((prueba) => prueba.estado === 'failed' || prueba.estado === 'broken')) resultado = 'fallido';
    else if (aprobado) resultado = 'aprobado';
    else if (detalle.some((prueba) => prueba.estado === 'sin prueba')) resultado = 'sin prueba';
    else resultado = 'fallido';
    return { id, clausula, resultado, detalle };
  });
  const aprobados = filas.filter((fila) => fila.resultado === 'aprobado').length;
  return {
    congelado: true,
    aprobados,
    total: 55,
    texto: `${aprobados}/55`,
    filas,
    nota: 'Un RF está aprobado solo si todas sus pruebas pasaron y cada una trae la cláusula congelada.'
  };
}

function leerSurefire(directorio) {
  if (!existsSync(directorio)) {
    return { presente: false, pruebas: 0, fallos: 0, errores: 0, omitidas: 0, archivos: 0 };
  }
  let pruebas = 0;
  let fallos = 0;
  let errores = 0;
  let omitidas = 0;
  let archivos = 0;
  for (const nombre of readdirSync(directorio)) {
    if (!nombre.startsWith('TEST-') || !nombre.endsWith('.xml')) continue;
    const texto = readFileSync(path.join(directorio, nombre), 'utf8');
    const etiqueta = texto.match(/<testsuite\b[^>]*>/);
    if (!etiqueta) continue;
    archivos += 1;
    pruebas += numero(etiqueta[0], 'tests');
    fallos += numero(etiqueta[0], 'failures');
    errores += numero(etiqueta[0], 'errors');
    omitidas += numero(etiqueta[0], 'skipped');
  }
  return { presente: archivos > 0, pruebas, fallos, errores, omitidas, archivos };
}

function leerJacoco(ruta) {
  if (!existsSync(ruta)) return { presente: false, contadores: [] };
  const texto = readFileSync(ruta, 'utf8');
  const contadores = [];
  for (const tipo of ['INSTRUCTION', 'BRANCH', 'LINE', 'METHOD']) {
    const coincidencias = [...texto.matchAll(new RegExp(`<counter type="${tipo}" missed="(\\d+)" covered="(\\d+)"\\s*/>`, 'g'))];
    const ultima = coincidencias.at(-1);
    if (!ultima) continue;
    const missed = Number(ultima[1]);
    const covered = Number(ultima[2]);
    const total = missed + covered;
    contadores.push({
      tipo,
      missed,
      covered,
      porcentaje: total === 0 ? null : Math.floor((covered * 1000) / total) / 10
    });
  }
  return { presente: contadores.length > 0, contadores };
}

function numero(etiqueta, atributo) {
  const hallado = etiqueta.match(new RegExp(`${atributo}="(\\d+)"`));
  return hallado ? Number(hallado[1]) : 0;
}

function leerTiempos(ruta) {
  if (!existsSync(ruta)) {
    return { presente: false, filas: [], porcentaje: null, nota: 'pendiente de medición humana' };
  }
  const lineas = readFileSync(ruta, 'utf8').split(/\r?\n/).filter((linea) => linea.trim() !== '');
  const cuerpo = lineas.slice(1).map((linea) => {
    const [caso, instancia, tipo, actual, yaiku, quien, dia] = linea.split(',');
    return {
      caso: caso ?? '',
      instancia: instancia ?? '',
      tipo: tipo ?? '',
      actual: vacio(actual) ? 'pendiente de medición humana' : actual,
      yaiku: vacio(yaiku) ? 'pendiente de medición humana' : yaiku,
      quien: vacio(quien) ? 'pendiente de medición humana' : quien,
      dia: vacio(dia) ? 'pendiente de medición humana' : dia
    };
  });
  const completas = cuerpo.filter((fila) => fila.actual !== 'pendiente de medición humana' && fila.yaiku !== 'pendiente de medición humana');
  let porcentaje = null;
  let nota = 'pendiente de medición humana';
  if (completas.length > 0 && completas.length === cuerpo.length && cuerpo.length > 0) {
    const promedio = (campo) => completas.reduce((suma, fila) => suma + Number(fila[campo]), 0) / completas.length;
    const base = promedio('actual');
    const plataforma = promedio('yaiku');
    if (base > 0 && Number.isFinite(base) && Number.isFinite(plataforma)) {
      porcentaje = ((base - plataforma) / base) * 100;
      nota = 'Casos equivalentes con las dos columnas llenas.';
    }
  }
  return { presente: true, filas: cuerpo, porcentaje, nota };
}

function vacio(valor) {
  return valor == null || valor.trim() === '';
}

function generarAllure(directorios) {
  if (directorios.length === 0) return;
  const bin = path.join(raiz, 'node_modules', 'allure', 'cli.js');
  if (!existsSync(bin)) return;
  const destino = path.join(raiz, 'e2e', 'allure-report');
  try {
    execFileSync(process.execPath, [bin, 'generate', ...directorios, '--output', destino, '--clean'], {
      cwd: raiz,
      stdio: 'ignore'
    });
  } catch {
    // El informe propio ya quedó escrito. El HTML de Allure es adicional.
  }
}

export function markdown(dato) {
  const bd = dato.baseDeDatos ?? {
    motor: 'pendiente de corrida',
    produccion: 'sin verificar',
    paridad: 'sin verificar'
  };
  const lineas = [
    '# Evidencia Yaiku',
    '',
    `- Fecha: ${dato.fecha}`,
    `- Git: ${dato.git}`,
    `- Navegadores: ${dato.navegadores.join(', ')}`,
    `- Base de datos (evidencia): ${bd.motor}`,
    `- Base de datos (producción): ${bd.produccion}`,
    `- Paridad de motor: ${bd.paridad}`,
    '',
    '## Cumplimiento funcional',
    '',
    dato.funcional.nota,
    '',
    `Resultado: ${dato.funcional.texto}.`,
    ''
  ];
  if (dato.funcional.filas.length > 0) {
    lineas.push('| RF | Resultado |', '|---|---|');
    for (const fila of dato.funcional.filas) {
      lineas.push(`| ${fila.id} | ${fila.resultado} |`);
    }
    lineas.push('');
  }
  lineas.push('## Tiempo', '', dato.tiempos.nota, '');
  if (dato.tiempos.porcentaje == null) {
    lineas.push('Porcentaje: pendiente de medición humana.', '');
  } else {
    lineas.push(`Porcentaje: ${dato.tiempos.porcentaje.toFixed(2)} %.`, '');
  }
  lineas.push('## Tareas', '', tareasTexto(dato.tareas), '');
  lineas.push(
    '## Backend',
    '',
    dato.surefire.presente
      ? `Surefire: ${dato.surefire.pruebas} pruebas, ${dato.surefire.fallos} fallos, ${dato.surefire.errores} errores, ${dato.surefire.omitidas} omitidas, ${dato.surefire.archivos} archivos.`
      : 'Surefire: pendiente de corrida.',
    ''
  );
  if (!dato.cobertura.presente) {
    lineas.push('JaCoCo: pendiente de corrida. Sin umbral.', '');
  } else {
    lineas.push('JaCoCo, sin umbral:');
    for (const contador of dato.cobertura.contadores) {
      const texto = contador.porcentaje == null ? 'sin líneas' : `${contador.porcentaje} %`;
      lineas.push(`- ${contador.tipo}: ${contador.covered} cubiertas, ${contador.missed} sin cubrir, ${texto}`);
    }
    lineas.push('');
  }
  lineas.push(`Resultados Allure leídos: ${dato.allure}.`, '');
  return lineas.join('\n');
}

function tareasTexto(dato) {
  if (!dato || !Array.isArray(dato.tareas)) {
    return 'pendiente de medición humana';
  }
  return dato.tareas.map((tarea) => {
    const persona = tarea.requierePersona == null
      ? 'pendiente de medición humana'
      : (tarea.requierePersona ? 'manual' : 'sin acción de la persona');
    return `${tarea.id} ${tarea.instancia}: ${persona}`;
  }).join('\n');
}

function html(dato) {
  const cuerpo = markdown(dato)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;');
  return `<!DOCTYPE html>
<html lang="es">
<head><meta charset="utf-8"><title>Evidencia Yaiku</title></head>
<body><pre>${cuerpo}</pre></body>
</html>
`;
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  generarInforme();
}
