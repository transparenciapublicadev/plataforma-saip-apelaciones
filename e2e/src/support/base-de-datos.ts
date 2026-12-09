const MENSAJE = 'La base e2e solo acepta PostgreSQL en localhost para pruebas. No usa la base de desarrollo ni Azure.';

export function exigirBaseLocalDePrueba(url: string): void {
  const sinJdbc = url.startsWith('jdbc:') ? url.slice('jdbc:'.length) : url;
  let parsed: URL;
  try {
    parsed = new URL(sinJdbc);
  } catch {
    throw new Error(MENSAJE);
  }
  const protocolo = parsed.protocol.replace(':', '').toLowerCase();
  const host = parsed.hostname.replace(/^\[|\]$/g, '').toLowerCase();
  const puerto = parsed.port;
  const nombre = decodeURIComponent(parsed.pathname.replace(/^\//, '')).toLowerCase();
  const texto = url.toLowerCase();
  const local = host === 'localhost' || host === '127.0.0.1' || host === '::1';
  const postgres = protocolo === 'postgresql' || protocolo === 'postgres';
  const desarrollo = puerto === '5432' || nombre === 'saip_db' || nombre.includes('saip_db');
  const azure = texto.includes('azure')
    || texto.includes('supabase')
    || host.endsWith('.database.windows.net')
    || host.endsWith('.supabase.co');
  if (!postgres || !local || puerto === '' || desarrollo || azure || nombre === '') {
    throw new Error(MENSAJE);
  }
}
