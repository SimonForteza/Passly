// Mediciones de la web de Passly (PAS-64): Lighthouse (accesibilidad), axe y capturas responsive.
//
//   WEB_URL=http://localhost:4173 CHROME_PATH=/ruta/a/chrome node medir.mjs
//
// Necesita la web compilada (npm run build + vite preview, o el Compose) y el backend con el perfil
// demo. Escribe en docs/evidencia/: accesibilidad.json, lighthouse/*.html y responsive/*.png.
// Termina con error si una pantalla queda por debajo de 90 o tiene violaciones críticas o serias.
import { mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { createRequire } from 'node:module';
import lighthouse from 'lighthouse';
import puppeteer from 'puppeteer-core';

const require = createRequire(import.meta.url);
const WEB = process.env.WEB_URL ?? 'http://localhost:4173';
const CHROME = process.env.CHROME_PATH;
const CLAVE = 'passly1234';
const MINIMO = 90;
const ANCHOS = [360, 768, 1280];
const SALIDA = new URL('../../docs/evidencia/', import.meta.url).pathname;
mkdirSync(SALIDA + 'lighthouse', { recursive: true });
mkdirSync(SALIDA + 'responsive', { recursive: true });
const AXE = readFileSync(require.resolve('axe-core/axe.min.js'), 'utf8');

// Lighthouse con su configuración por defecto (celular emulado), solo accesibilidad. Sin borrar el
// almacenamiento: la sesión vive en sessionStorage y el carrito en la cookie.
const CONFIG = {
  extends: 'lighthouse:default',
  settings: { onlyCategories: ['accessibility'], disableStorageReset: true, throttlingMethod: 'provided' },
};

const browser = await puppeteer.launch({ executablePath: CHROME, headless: true, args: ['--no-sandbox'] });

async function sesion(email) {
  const contexto = await browser.createBrowserContext();
  const page = await contexto.newPage();
  page.setDefaultTimeout(20000);
  await page.setViewport({ width: 1280, height: 900 });
  if (email) {
    await page.goto(WEB + '/login', { waitUntil: 'networkidle0' });
    await page.type('input[type=email]', email);
    await page.type('input[type=password]', CLAVE);
    await Promise.all([page.waitForNavigation({ waitUntil: 'networkidle0' }), page.click('form button[type=submit]')]);
  }
  return page;
}

async function clic(page, texto) {
  const boton = await page.waitForSelector(`::-p-aria([name="${texto}"][role="button"])`);
  await boton.click();
}

// Cada pantalla: quién la ve, la ruta y lo que hay que hacer antes de medirla.
const PANTALLAS = [
  { id: 'cartelera', nombre: 'Cartelera', ruta: '/' },
  { id: 'detalle', nombre: 'Detalle de evento', ruta: '/eventos/1' },
  { id: 'login', nombre: 'Ingresar', ruta: '/login' },
  {
    id: 'carrito', nombre: 'Carrito y pago', ruta: '/carrito', usuario: 'comprador@passly.test',
    antes: async (page) => {
      await page.goto(WEB + '/eventos/1', { waitUntil: 'networkidle0' });
      await clic(page, 'Sumar una entrada General');
      await clic(page, 'Continuar al pago');
      await page.waitForSelector('::-p-text(Tus datos)');
    },
  },
  { id: 'mis-entradas', nombre: 'Mis entradas', ruta: '/mis-ordenes', usuario: 'comprador@passly.test' },
  { id: 'gestion-evento', nombre: 'Gestión del evento', ruta: '/productoras/1/eventos/1', usuario: 'organizador@passly.test' },
  { id: 'validar', nombre: 'Validar entradas', ruta: '/validar', usuario: 'validador@passly.test' },
];

const resultados = [];
for (const pantalla of PANTALLAS) {
  const page = await sesion(pantalla.usuario);
  if (pantalla.antes) await pantalla.antes(page);
  const url = WEB + pantalla.ruta;

  const informe = await lighthouse(url, { output: 'html', logLevel: 'error' }, CONFIG, page);
  writeFileSync(`${SALIDA}lighthouse/${pantalla.id}.html`, informe.report);
  const categoria = informe.lhr.categories.accessibility;
  const fallidas = Object.values(informe.lhr.audits)
    .filter((a) => a.score === 0 && categoria.auditRefs.some((r) => r.id === a.id && r.weight > 0))
    .map((a) => `${a.id}: ${a.title}`);

  // axe sobre la misma pantalla, a escritorio, con las reglas WCAG 2.1 A y AA.
  await page.setViewport({ width: 1280, height: 900 });
  await page.goto(url, { waitUntil: 'networkidle0' });
  await page.addScriptTag({ content: AXE });
  const axe = await page.evaluate(async () => {
    // eslint-disable-next-line no-undef
    const r = await axe.run(document, { runOnly: { type: 'tag', values: ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'] } });
    return r.violations.map((v) => ({ id: v.id, impacto: v.impact, ayuda: v.help, nodos: v.nodes.slice(0, 5).map((n) => n.target.join(' ')) }));
  });

  for (const ancho of ANCHOS) {
    await page.setViewport({ width: ancho, height: 900 });
    await page.goto(url, { waitUntil: 'networkidle0' });
    const desborde = await page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth);
    await page.screenshot({ path: `${SALIDA}responsive/${pantalla.id}-${ancho}.png`, fullPage: true });
    if (desborde > 0) axe.push({ id: 'scroll-horizontal', impacto: 'serious', ayuda: `${desborde}px de scroll horizontal a ${ancho}px`, nodos: [] });
  }

  const puntaje = Math.round(categoria.score * 100);
  resultados.push({ ...pantalla, antes: undefined, usuario: pantalla.usuario ?? 'sin sesión', puntaje, auditoriasFallidas: fallidas, axe });
  console.log(`${pantalla.nombre}: Lighthouse ${puntaje}; axe ${axe.length ? axe.map((v) => `${v.id} (${v.impacto})`).join(', ') : 'sin violaciones'}`);
  await page.browserContext().close();
}
await browser.close();

writeFileSync(SALIDA + 'accesibilidad.json', JSON.stringify({ fecha: new Date().toISOString(), web: WEB, resultados }, null, 2) + '\n');
const malas = resultados.filter((r) => r.puntaje < MINIMO || r.axe.some((v) => ['critical', 'serious'].includes(v.impacto)));
if (malas.length) {
  console.error(`No cumplen: ${malas.map((r) => r.nombre).join(', ')}`);
  process.exitCode = 1;
}
