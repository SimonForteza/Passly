/**
 * Dirección del backend, fija al compilar: el validador solo escribe email y contraseña.
 *
 * Por defecto es el despliegue de Railway, por HTTPS. Para apuntar a otro backend (por ejemplo,
 * la notebook en la red local durante el desarrollo) se define `EXPO_PUBLIC_PASSLY_API_URL` en
 * `app-validador/.env` antes de compilar (ver `.env.example`). No es un secreto: es una URL pública
 * y Expo la incrusta en el bundle.
 *
 * En un build de release solo se acepta HTTPS: la contraseña y el token nunca viajan en claro. Un
 * build de desarrollo (`__DEV__`) admite `http://` para hablarle a la notebook.
 */
const POR_DEFECTO = 'https://web-production-1548baed.up.railway.app';

/** "https://host///" -> "https://host". Sin regex: SonarCloud S8786. */
function sinBarraFinal(url: string): string {
  let fin = url.length;
  while (fin > 0 && url[fin - 1] === '/') fin--;
  return url.slice(0, fin);
}

function resolverServidor(): { url: string; error: string | null } {
  const configurado = (process.env.EXPO_PUBLIC_PASSLY_API_URL ?? '').trim();
  const url = sinBarraFinal(configurado || POR_DEFECTO);
  if (url.startsWith('https://')) return { url, error: null };
  if (__DEV__ && url.startsWith('http://')) return { url, error: null };
  return {
    url,
    error: 'La app está mal configurada: el servidor tiene que usar HTTPS. Avisale a quien la instaló.',
  };
}

export const SERVIDOR = resolverServidor();

/** Solo el host, para mostrar a qué backend se conecta la app sin exponer rutas. */
export function hostDelServidor(): string {
  const sinEsquema = SERVIDOR.url.slice(SERVIDOR.url.indexOf('//') + 2);
  const barra = sinEsquema.indexOf('/');
  return barra === -1 ? sinEsquema : sinEsquema.slice(0, barra);
}
