import { expect, test, type Page } from '@playwright/test';

// PAS-56: tres temas que se cambian en vivo, se recuerdan y conservan el contraste.
const temas = [
  { boton: 'Tema normal', atributo: null, fondo: 'rgb(8, 8, 10)' },
  { boton: 'Tema oscuro', atributo: 'oscuro', fondo: 'rgb(0, 0, 0)' },
  { boton: 'Tema claro', atributo: 'claro', fondo: 'rgb(247, 247, 248)' },
] as const;

// Pares [texto, fondo] que se usan para texto de tamaño normal. WCAG AA pide 4,5:1.
const pares: [string, string][] = [
  ...['bg', 'surface', 'surface-alt'].flatMap((fondo): [string, string][] =>
    ['texto', 'texto-secundario', 'texto-terciario', 'acento-legible', 'exito', 'advertencia'].map(
      (texto) => [texto, fondo],
    ),
  ),
  ['acento-texto', 'acento'],
  ['sobre-acento', 'acento'],
  ['sobre-acento', 'acento-profundo'],
  ['acento-hover', 'acento-tinte'],
  ['texto', 'acento-tinte'],
  ['exito', 'exito-tinte'],
];

const fondoDeLaPagina = (page: Page) =>
  page.evaluate(() => getComputedStyle(document.body).backgroundColor);

const contrastes = (page: Page) =>
  page.evaluate((lista) => {
    const luminancia = (nombre: string) => {
      const hex = getComputedStyle(document.documentElement)
        .getPropertyValue(`--color-${nombre}`)
        .trim();
      const [r, g, b] = [1, 3, 5].map((i) => {
        const canal = parseInt(hex.slice(i, i + 2), 16) / 255;
        return canal <= 0.03928 ? canal / 12.92 : ((canal + 0.055) / 1.055) ** 2.4;
      });
      return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    };
    return lista.map(([texto, fondo]) => {
      const [claro, oscuro] = [luminancia(texto), luminancia(fondo)].sort((a, b) => b - a);
      return { par: `${texto} sobre ${fondo}`, valor: (claro + 0.05) / (oscuro + 0.05) };
    });
  }, pares);

test('los tres temas se cambian en vivo y mantienen el contraste', async ({ page }) => {
  await page.goto('/');
  await expect(page.getByRole('button', { name: 'Tema normal' })).toHaveAttribute('aria-pressed', 'true');
  // Si la página se recargara, esta marca desaparecería.
  await page.evaluate(() => Object.assign(window, { sinRecargar: true }));

  for (const tema of [temas[2], temas[1], temas[0]]) {
    await page.getByRole('button', { name: tema.boton }).click();
    await expect(page.getByRole('button', { name: tema.boton })).toHaveAttribute('aria-pressed', 'true');
    expect(await page.locator('html').getAttribute('data-tema')).toBe(tema.atributo);
    expect(await fondoDeLaPagina(page)).toBe(tema.fondo);
    for (const { par, valor } of await contrastes(page)) {
      expect.soft(valor, `${tema.boton}: ${par}`).toBeGreaterThanOrEqual(4.5);
    }
  }

  expect(await page.evaluate(() => 'sinRecargar' in window)).toBe(true);
});

test('el tema elegido se recuerda al recargar', async ({ page }) => {
  await page.goto('/');
  await page.getByRole('button', { name: 'Tema claro' }).click();
  await page.reload();
  await expect(page.getByRole('button', { name: 'Tema claro' })).toHaveAttribute('aria-pressed', 'true');
  expect(await fondoDeLaPagina(page)).toBe(temas[2].fondo);
});
