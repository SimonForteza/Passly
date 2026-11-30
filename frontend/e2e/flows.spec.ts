import { expect, test, type Page } from '@playwright/test';

const password = 'passly1234';
const eventName = 'Festival de Jazz - Verano';

async function login(page: Page, email: string) {
  await page.goto('/login');
  await page.getByLabel('Email').fill(email);
  await page.getByLabel('Contraseña').fill(password);
  await page.getByRole('button', { name: 'Ingresar' }).click();
  await expect(page).not.toHaveURL(/\/login$/);
}

async function openEvent(page: Page) {
  await page.goto('/');
  await page.getByRole('link', { name: new RegExp(eventName) }).click();
  await expect(page.getByRole('heading', { name: eventName })).toBeVisible();
  await page.getByRole('button', { name: 'Sumar una entrada General' }).click();
}

async function fillCard(page: Page, numero = '4242 4242 4242 4242') {
  await page.getByLabel('Número de tarjeta').fill(numero);
  await page.getByLabel('Titular').fill('Prueba E2E');
  await page.getByLabel('Vencimiento').fill('12/30');
  await page.getByLabel('Código de seguridad').fill('123');
}

async function buyAsGuest(page: Page, email: string) {
  await openEvent(page);
  await page.getByRole('button', { name: 'Continuar como invitado' }).click();
  await expect(page.getByRole('heading', { name: 'Continuar como invitado' })).toBeVisible();
  await page.getByLabel('Nombre', { exact: true }).fill('Invitado E2E');
  await page.getByLabel('Email', { exact: true }).fill(email);
  await fillCard(page);
  await page.getByRole('button', { name: /^Pagar/ }).click();
  await expect(page).toHaveURL(/\/orden-invitado#/);
  await expect(page.getByRole('heading', { name: 'Compra confirmada' })).toBeVisible();
}

test('comprador inicia sesión, compra una entrada y ve su QR', async ({ page }) => {
  await login(page, 'comprador@passly.test');
  await openEvent(page);
  await page.getByRole('button', { name: 'Continuar al pago' }).click();
  await expect(page.getByRole('heading', { name: 'Tus datos' })).toBeVisible();
  await fillCard(page);
  await page.getByRole('button', { name: /^Pagar/ }).click();
  await expect(page.getByRole('heading', { name: 'Compra confirmada' })).toBeVisible();
  await expect(page.getByRole('img', { name: `QR de tu entrada para ${eventName}` })).toBeVisible();
});

test('un pago rechazado abre el popup y deja al comprador en el checkout con su carrito', async ({ page }) => {
  await login(page, 'comprador@passly.test');
  await openEvent(page);
  await page.getByRole('button', { name: 'Continuar al pago' }).click();
  await expect(page.getByRole('heading', { name: 'Tus datos' })).toBeVisible();
  await fillCard(page, '4000 0000 0000 0002');
  await page.getByRole('button', { name: /^Pagar/ }).click();
  const popup = page.getByRole('alertdialog', { name: 'Pago rechazado' });
  await expect(popup).toBeVisible();
  await expect(page).toHaveURL(/\/carrito$/);
  await popup.getByRole('button', { name: 'Probar de nuevo' }).click();
  await expect(popup).toBeHidden();
  await expect(page.getByLabel('Número de tarjeta')).toBeFocused();
  await expect(page.getByLabel('Número de tarjeta')).toHaveValue('');
  await expect(page.getByText('Tu carrito está vacío')).toHaveCount(0);
  await fillCard(page);
  await page.getByRole('button', { name: /^Reintentar pago/ }).click();
  await expect(page.getByRole('heading', { name: 'Compra confirmada' })).toBeVisible();
});

test('con entradas de dos eventos en una compra, cada detalle muestra solo su evento (DEF-020)', async ({ page }) => {
  const otroEvento = 'Conferencia Tech 2027';
  const qrDe = (evento: string) => page.getByRole('img', { name: `QR de tu entrada para ${evento}` });
  await login(page, 'comprador@passly.test');
  await openEvent(page);
  await page.getByRole('button', { name: 'Continuar al pago' }).click();
  await expect(page.getByRole('heading', { name: 'Tus datos' })).toBeVisible();
  // Se vuelve a la cartelera dentro de la web: recargar puede vaciar el carrito (DEF-013).
  await page.getByRole('link', { name: 'Eventos', exact: true }).click();
  await page.getByRole('link', { name: new RegExp(otroEvento) }).click();
  await expect(page.getByRole('heading', { name: otroEvento })).toBeVisible();
  await page.getByRole('button', { name: 'Sumar una entrada General' }).click();
  await page.getByRole('button', { name: 'Continuar al pago' }).click();
  await fillCard(page);
  await page.getByRole('button', { name: /^Pagar/ }).click();
  await expect(page.getByRole('heading', { name: 'Compra confirmada' })).toBeVisible();
  // Recién comprada se ve la orden entera.
  await expect(qrDe(eventName)).toHaveCount(1);
  await expect(qrDe(otroEvento)).toHaveCount(1);
  const orden = (await page.getByText(/^Orden #\d+$/).textContent())!.trim();

  await page.goto('/mis-ordenes');
  await page.locator('.tarjeta-orden', { hasText: eventName })
    .filter({ has: page.getByText(orden, { exact: true }) })
    .getByRole('link', { name: 'Ver detalle' }).click();
  await expect(qrDe(eventName)).toHaveCount(1);
  await expect(qrDe(otroEvento)).toHaveCount(0);

  await page.getByRole('link', { name: otroEvento }).click();
  await expect(qrDe(otroEvento)).toHaveCount(1);
  await expect(qrDe(eventName)).toHaveCount(0);
});

test('invitado compra y recupera su orden con el enlace privado', async ({ page }) => {
  const email = `invitado-${Date.now()}@passly.test`;
  await buyAsGuest(page, email);
  const recoveryUrl = page.url();
  await page.goto('/');
  await page.goto(recoveryUrl);
  await expect(page.getByText(email)).toBeVisible();
  await expect(page.getByRole('img', { name: `QR de tu entrada para ${eventName}` })).toBeVisible();
});

test('organizador crea y publica un evento que aparece en cartelera', async ({ page }) => {
  const name = `E2E publicado ${Date.now()}`;
  await login(page, 'organizador@passly.test');
  await page.goto('/productoras');
  await page.getByRole('link', { name: 'Abrir panel' }).first().click();
  await page.getByRole('link', { name: 'Eventos', exact: true }).click();
  await page.getByRole('link', { name: /Crear evento/ }).click();
  await page.getByLabel('Nombre', { exact: true }).first().fill(name);
  await page.getByLabel('Descripción').fill('Evento creado desde Playwright.');
  const future = new Date(Date.now() + 60 * 24 * 60 * 60 * 1000);
  await page.getByLabel('Fecha', { exact: true }).fill(future.toISOString().slice(0, 10));
  await page.getByLabel('Hora', { exact: true }).fill('20:00');
  await page.getByLabel('Lugar', { exact: true }).fill('CABA');
  await page.getByLabel('Nombre', { exact: true }).nth(1).fill('General E2E');
  await page.getByLabel('Precio', { exact: true }).fill('1000');
  await page.getByLabel('Cupo', { exact: true }).fill('25');
  await page.getByRole('button', { name: 'Guardar borrador' }).click();
  await expect(page.getByRole('heading', { name })).toBeVisible();
  await page.getByRole('button', { name: 'Revisar y publicar' }).click();
  await page.getByRole('dialog').getByRole('button', { name: 'Publicar evento' }).click();
  await expect(page.getByText('Evento publicado. Sus entradas ya están a la venta.')).toBeVisible();
  await page.goto('/');
  await page.getByRole('link', { name: new RegExp(name) }).click();
  await expect(page.getByRole('heading', { name })).toBeVisible();
  await expect(page.getByText('A la venta')).toBeVisible();
});

test('validador acepta el QR y rechaza como usado el segundo escaneo', async ({ page, context }) => {
  const guest = await context.newPage();
  const email = `scan-${Date.now()}@passly.test`;
  await buyAsGuest(guest, email);
  await guest.getByText('Alternativa para ingreso manual').click();
  const qr = await guest.locator('details code').innerText();

  await login(page, 'validador@passly.test');
  await page.goto('/validar');
  const evento = page.getByRole('combobox', { name: /Evento/ });
  await evento.selectOption({ label: eventName + ' · Aurora Producciones' });
  const qrField = page.getByLabel('Ingreso manual del QR');
  await qrField.fill(qr);
  await page.getByRole('button', { name: 'Validar entrada' }).click();
  await expect(page.getByRole('heading', { name: 'Válido', exact: true })).toBeVisible();
  await page.getByRole('button', { name: 'Validar siguiente entrada' }).click();
  await qrField.fill(qr);
  await page.getByRole('button', { name: 'Validar entrada' }).click();
  await expect(page.getByRole('heading', { name: 'Ya usado', exact: true })).toBeVisible();
});

test('credenciales incorrectas muestran error y no crean sesión', async ({ page }) => {
  await page.goto('/login');
  await page.getByLabel('Email').fill('comprador@passly.test');
  await page.getByLabel('Contraseña').fill('incorrecta');
  await page.getByRole('button', { name: 'Ingresar' }).click();
  await expect(page.getByRole('alert')).toHaveText('Email o contraseña inválidos.');
  await expect(page).toHaveURL(/\/login$/);
  expect(await page.evaluate(() => sessionStorage.getItem('passly.sesion'))).toBeNull();
});

// DEF-006: el botón del encabezado tiene que recordar desde qué evento se ingresó.
test('quien se registra desde el encabezado vuelve al mismo evento', async ({ page }) => {
  await page.goto('/');
  await page.getByRole('link', { name: new RegExp(eventName) }).click();
  await expect(page.getByRole('heading', { name: eventName })).toBeVisible();
  const urlDelEvento = page.url();
  await page.getByRole('link', { name: 'Ingresar', exact: true }).click();
  await page.getByRole('link', { name: 'Crear una' }).click();
  await page.getByLabel('Nombre', { exact: true }).fill('Alta E2E');
  await page.getByLabel('Email').fill(`alta-${Date.now()}@passly.test`);
  await page.getByLabel('Contraseña').fill(password);
  await page.getByRole('button', { name: 'Crear cuenta' }).click();
  await expect(page).toHaveURL(urlDelEvento);
  await expect(page.getByRole('button', { name: 'Continuar al pago' })).toBeVisible();
});

// DEF-009: el diálogo tiene que decir lo que pasa al cancelar (HU-14). No cancela el evento.
test('el diálogo de cancelación avisa que se manda un correo y que no hay reintegros', async ({ page }) => {
  await login(page, 'organizador@passly.test');
  await page.goto('/productoras');
  await page.getByRole('link', { name: 'Abrir panel' }).first().click();
  await page.getByRole('link', { name: 'Eventos', exact: true }).click();
  await page.getByRole('link', { name: eventName, exact: true }).click();
  await page.getByRole('button', { name: 'Cancelar evento' }).click();
  const dialogo = page.getByRole('dialog');
  await expect(dialogo).toContainText('cada uno recibe un correo con el aviso');
  await expect(dialogo).toContainText('Passly no gestiona reintegros');
  await dialogo.getByRole('button', { name: 'Volver' }).click();
  await expect(dialogo).toBeHidden();
});
