// Saca las capturas del manual de usuario contra el sistema levantado con `docker compose up`
// (perfil demo: web en http://localhost:3000, Mailpit en http://localhost:8025).
//
// Uso, desde frontend/ (ahí está Playwright):
//   node ../docs/entrega-final/latex/capturar-manual.mjs
//
// Usa solo las cuentas de demostración del perfil demo. Las capturas quedan en
// docs/entrega-final/latex/capturas/.
import { createRequire } from 'node:module';
import { mkdirSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const { chromium, expect } = createRequire(join(process.cwd(), 'package.json'))('@playwright/test');

const WEB = process.env.WEB ?? 'http://localhost:3000';
const MAILPIT = process.env.MAILPIT ?? 'http://localhost:8025';
const CLAVE = 'passly1234';
const EVENTO = 'Festival de Jazz - Verano';
const SALIDA = join(dirname(fileURLToPath(import.meta.url)), 'capturas');
mkdirSync(SALIDA, { recursive: true });

const SOLO = process.env.SOLO; // por ejemplo SOLO=validador,admin
const corre = (seccion) => !SOLO || SOLO.split(',').includes(seccion);
const navegador = await chromium.launch();
const escritorio = { viewport: { width: 1280, height: 800 }, deviceScaleFactor: 1.5, locale: 'es-AR' };
const celular = { viewport: { width: 390, height: 844 }, deviceScaleFactor: 2, isMobile: true, hasTouch: true, locale: 'es-AR' };

async function foto(pagina, nombre, opciones = {}) {
  await pagina.waitForTimeout(400);
  await pagina.screenshot({ path: join(SALIDA, `${nombre}.png`), ...opciones });
  console.log('  ', nombre);
}

async function nueva(contexto = escritorio) {
  const ctx = await navegador.newContext(contexto);
  return ctx.newPage();
}

async function ingresar(p, email) {
  await p.goto(`${WEB}/login`);
  await p.getByLabel('Email').fill(email);
  await p.getByLabel('Contraseña').fill(CLAVE);
  await p.getByRole('button', { name: 'Ingresar' }).click();
  await expect(p).not.toHaveURL(/\/login$/);
}

async function abrirEventoYSumar(p) {
  await p.goto(WEB);
  await p.getByRole('link', { name: new RegExp(EVENTO) }).first().click();
  await expect(p.getByRole('heading', { name: EVENTO })).toBeVisible();
  await p.getByRole('button', { name: 'Sumar una entrada General' }).click();
}

async function tarjeta(p, numero = '4242 4242 4242 4242') {
  await p.getByLabel('Número de tarjeta').fill(numero);
  await p.getByLabel('Titular').fill('Carla Compradora');
  await p.getByLabel('Vencimiento').fill('12/30');
  await p.getByLabel('Código de seguridad').fill('123');
}

async function mensajes() {
  const r = await fetch(`${MAILPIT}/api/v1/messages?limit=50`);
  return (await r.json()).messages ?? [];
}

async function fotoDeMail(asunto, nombre) {
  const m = (await mensajes()).find((x) => x.Subject.includes(asunto));
  if (!m) { console.log('   (sin mail con asunto', asunto + ')'); return; }
  const p = await nueva({ ...escritorio, viewport: { width: 1100, height: 900 } });
  await p.goto(`${MAILPIT}/view/${m.ID}`);
  await p.waitForLoadState('networkidle');
  await foto(p, nombre);
  await p.context().close();
}

console.log('== Comprador');
if (corre('comprador')) {
  const p = await nueva();
  await p.goto(WEB);
  await expect(p.getByRole('link', { name: new RegExp(EVENTO) }).first()).toBeVisible();
  await foto(p, '01-cartelera');

  await p.goto(`${WEB}/registro`);
  await foto(p, '02-registro');

  await ingresar(p, 'comprador@passly.test');
  await abrirEventoYSumar(p);
  await p.getByRole('button', { name: 'Sumar una entrada General' }).click();
  await foto(p, '03-detalle-evento');

  await p.getByRole('button', { name: 'Continuar al pago' }).click();
  await expect(p.getByRole('heading', { name: 'Tus datos' })).toBeVisible();
  await tarjeta(p, '4000 0000 0000 0002');
  await foto(p, '04-checkout');

  await p.getByRole('button', { name: /^Pagar/ }).click();
  const popup = p.getByRole('alertdialog', { name: 'Pago rechazado' });
  await expect(popup).toBeVisible();
  await foto(p, '05-pago-rechazado');
  await popup.getByRole('button', { name: 'Probar de nuevo' }).click();

  await tarjeta(p);
  await p.getByRole('button', { name: /^Reintentar pago/ }).click();
  await expect(p.getByRole('heading', { name: 'Compra confirmada' })).toBeVisible();
  await foto(p, '06-compra-confirmada');

  // La factura sale por la cola y AFIP (SOAP): se espera a que esté autorizada.
  const url = p.url();
  for (let i = 0; i < 15; i++) {
    await p.goto(url);
    if (await p.getByText('Factura emitida por AFIP').count()) break;
    await p.waitForTimeout(1000);
  }
  await foto(p, '07-detalle-orden-factura', { fullPage: true });

  await p.getByRole('link', { name: 'Mis entradas', exact: true }).first().click();
  await p.waitForLoadState('networkidle');
  await foto(p, '08-mis-entradas');

  await p.goto(`${WEB}/perfil`);
  await p.waitForLoadState('networkidle');
  await p.getByRole('button', { name: 'Tema claro' }).first().click();
  await p.goto(WEB);
  await p.waitForLoadState('networkidle');
  await foto(p, '09-tema-claro');
  await p.getByRole('button', { name: 'Tema oscuro' }).first().click();
  await p.context().close();
}

console.log('== Celular');
if (corre('celular')) {
  const p = await nueva(celular);
  await p.goto(WEB);
  await p.waitForLoadState('networkidle');
  await foto(p, '10-celular-cartelera');
  await p.getByRole('button', { name: /Menú/ }).click();
  await foto(p, '11-celular-menu');
  await p.context().close();
}

console.log('== Mails');
if (corre('mails')) await new Promise((r) => setTimeout(r, 4000));
if (corre('mails')) {
  await fotoDeMail('Tus entradas de Passly', '12-mail-entradas');
  await fotoDeMail('Tu comprobante de Passly', '13-mail-comprobante');
}

console.log('== Organizador');
if (corre('organizador')) {
  const p = await nueva();
  await ingresar(p, 'organizador@passly.test');
  await p.goto(`${WEB}/productoras`);
  await p.waitForLoadState('networkidle');
  await foto(p, '14-mis-productoras');
  await p.goto(`${WEB}/productoras/1/eventos`);
  await p.waitForLoadState('networkidle');
  await foto(p, '15-eventos-de-productora');
  await p.goto(`${WEB}/productoras/1/eventos/nuevo`);
  await p.waitForLoadState('networkidle');
  await p.getByLabel('Nombre', { exact: true }).first().fill('Noche de jazz en el club');
  await p.getByRole('button', { name: /Sugerir descripción con IA/ }).click();
  await p.waitForTimeout(2500);
  await foto(p, '16-crear-evento', { fullPage: true });
  await p.goto(`${WEB}/productoras/1/eventos/1`);
  await p.waitForLoadState('networkidle');
  await foto(p, '17-gestion-evento', { fullPage: true });
  await p.goto(`${WEB}/productoras/1/backoffice`);
  await p.waitForLoadState('networkidle');
  await foto(p, '18-equipo', { fullPage: true });
  await p.context().close();
}

console.log('== Validador (web /validar)');
if (corre('validador')) {
  // Contenido de un QR real del comprador, sacado de la API como lo haría la app.
  const login = await fetch(`${WEB}/api/auth/login`, { method: 'POST', headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ email: 'comprador@passly.test', password: CLAVE }) }).then((r) => r.json());
  const auth = { Authorization: `Bearer ${login.token}` };
  const ordenes = await fetch(`${WEB}/api/ventas/compradores/${login.usuario.id}/ordenes`, { headers: auth }).then((r) => r.json());
  const ultima = ordenes.sort((a, b) => b.id - a.id)[0];
  const tickets = await fetch(`${WEB}/api/tickets/ordenes/${ultima.id}`, { headers: auth }).then((r) => r.json());
  const qr = tickets[0].contenidoQr;

  const p = await nueva(celular);
  await ingresar(p, 'validador@passly.test');
  await p.goto(`${WEB}/validar`);
  await p.waitForLoadState('networkidle');
  const selector = p.locator('select').first();
  const opciones = await selector.locator('option').allTextContents();
  await selector.selectOption({ label: opciones.find((o) => o.includes(EVENTO)) });
  await foto(p, '19-validar-inicio');
  for (const [contenido, nombre] of [[qr, '20-validar-valido'], [qr, '21-validar-ya-usado'], ['PASSLY:v1:falso', '22-validar-invalido']]) {
    await p.getByLabel('Ingreso manual del QR').fill(contenido);
    await p.getByRole('button', { name: 'Validar entrada' }).click();
    await p.waitForTimeout(700);
    await foto(p, nombre);
    await p.getByRole('button', { name: /Validar siguiente entrada/ }).click().catch(() => {});
    await p.waitForTimeout(400);
  }
  await p.context().close();
}

console.log('== Administrador');
if (corre('admin')) {
  const p = await nueva();
  await ingresar(p, 'admin@passly.test');
  await p.goto(`${WEB}/perfil`);
  await p.waitForLoadState('networkidle');
  await foto(p, '23-admin-alta-usuarios', { fullPage: true });
  await p.context().close();
}

await navegador.close();
console.log('Listo:', SALIDA);
