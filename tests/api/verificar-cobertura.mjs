// PAS-63: compara los endpoints declarados en los controllers con la colección de Postman.
// Falla si a algún endpoint le falta un caso de éxito o uno de error, si un request no pide la
// ruta que dice su nombre, o si la tabla docs/pruebas-de-api.md quedó desactualizada.
//
//   node verificar-cobertura.mjs             comprueba (lo que corre el CI)
//   node verificar-cobertura.mjs --escribir  además regenera la tabla
import { readFileSync, readdirSync, statSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';

const raiz = fileURLToPath(new URL('../../', import.meta.url));
const fuentes = join(raiz, 'backend/src/main/java/com/passly');
const tabla = join(raiz, 'docs/pruebas-de-api.md');

// El mock de la pasarela no es API de Passly: simula al proveedor externo.
const EXCLUIDOS = [/[\\/]pasarelamock[\\/]/];
// Endpoints de infraestructura que no salen de un controller.
const EXTRA = ['GET /actuator/health', 'GET /actuator/modulith'];

function archivos(dir) {
  return readdirSync(dir).flatMap((nombre) => {
    const ruta = join(dir, nombre);
    return statSync(ruta).isDirectory() ? archivos(ruta) : [ruta];
  });
}

// Primera cadena entre comillas de los argumentos de una anotacion, si los tiene: "(...)" justo
// despues del nombre. Se recorre a mano en vez de con una regex de opcionales anidados
// (SonarCloud S8786: tiempo super-lineal).
function rutaDeLaAnotacion(codigo, desde) {
  if (codigo[desde] !== '(') return '';
  const cierre = codigo.indexOf(')', desde);
  const argumentos = codigo.slice(desde, cierre === -1 ? undefined : cierre);
  const inicio = argumentos.indexOf('"');
  if (inicio === -1) return '';
  const fin = argumentos.indexOf('"', inicio + 1);
  return fin === -1 ? '' : argumentos.slice(inicio + 1, fin);
}

function endpointsDe(codigo) {
  const sinComentarios = codigo
    .replace(/\/\*[\s\S]*?\*\//g, '')
    .split('\n')
    .filter((linea) => !linea.trimStart().startsWith('//'))
    .join('\n');
  const mapeoDeClase = sinComentarios.indexOf('@RequestMapping');
  const base = mapeoDeClase === -1 ? '' : rutaDeLaAnotacion(sinComentarios, mapeoDeClase + '@RequestMapping'.length);
  return [...sinComentarios.matchAll(/@(Get|Post|Put|Delete|Patch)Mapping\b/g)].map((encontrado) => {
    const ruta = rutaDeLaAnotacion(sinComentarios, encontrado.index + encontrado[0].length);
    return `${encontrado[1].toUpperCase()} ${base}${ruta}`;
  });
}

// "/api/eventos/{id}" contra "/api/eventos/7": segmento por segmento; un {parametro} acepta
// cualquier valor no vacio sin "/". Sin regex armada en tiempo de ejecucion (S8786).
function coincideConLaPlantilla(plantilla, ruta) {
  const esperados = plantilla.split('/');
  const recibidos = ruta.split('/');
  return esperados.length === recibidos.length && esperados.every((segmento, i) =>
    segmento.startsWith('{') && segmento.endsWith('}') ? recibidos[i] !== '' : segmento === recibidos[i]);
}

// "METODO /ruta · status descripcion", sin regex de grupos con .+ (S8786).
const METODOS = new Set(['GET', 'POST', 'PUT', 'DELETE', 'PATCH']);
function partesDelNombre(nombre) {
  const separador = nombre.indexOf(' · ');
  if (separador === -1) return null;
  const [metodo, plantilla, ...resto] = nombre.slice(0, separador).split(' ');
  const detalle = nombre.slice(separador + 3);
  const status = detalle.slice(0, 3);
  const descripcion = detalle.slice(4);
  if (!METODOS.has(metodo) || !plantilla || resto.length || !/^\d{3}$/.test(status)
      || detalle[3] !== ' ' || !descripcion) {
    return null;
  }
  return [nombre, metodo, plantilla, status, descripcion];
}

const declarados = new Set(EXTRA);
for (const ruta of archivos(fuentes)) {
  if (!ruta.endsWith('.java') || EXCLUIDOS.some((p) => p.test(ruta))) continue;
  const codigo = readFileSync(ruta, 'utf8');
  if (/@RestController\b(?!Advice)/.test(codigo)) endpointsDe(codigo).forEach((e) => declarados.add(e));
}

const coleccion = JSON.parse(readFileSync(new URL('passly.postman_collection.json', import.meta.url), 'utf8'));
const errores = [];
const casos = new Map();
for (const carpeta of coleccion.item) {
  for (const item of carpeta.item) {
    const partes = partesDelNombre(item.name);
    if (!partes) {
      errores.push(`Nombre sin el formato "METODO /ruta · status descripción": ${item.name}`);
      continue;
    }
    const [, metodo, plantilla, status, descripcion] = partes;
    const clave = `${metodo} ${plantilla}`;
    const pedida = item.request.url.replace('{{baseUrl}}', '').split('?')[0];
    if (item.request.method !== metodo || !coincideConLaPlantilla(plantilla, pedida)) {
      errores.push(`${item.name}: pide ${item.request.method} ${pedida}`);
    }
    const script = item.event.find((e) => e.listen === 'test').script.exec.join('\n');
    if (!script.includes(`to.have.status(${status})`)) errores.push(`${item.name}: no comprueba el status ${status}`);
    if (!declarados.has(clave)) errores.push(`${item.name}: no hay ningún endpoint ${clave}`);
    if (!casos.has(clave)) casos.set(clave, new Map());
    const porStatus = casos.get(clave);
    if (!porStatus.has(status)) porStatus.set(status, descripcion);
  }
}

const filas = [...declarados].sort((a, b) => a.split(' ')[1].localeCompare(b.split(' ')[1]) || a.localeCompare(b));
const lista = (clave, filtro) =>
  [...(casos.get(clave) ?? [])]
    .filter(([s]) => filtro(Number(s)))
    .map(([s, d]) => `**${s}** ${d}`)
    .join('<br>');
for (const clave of filas) {
  if (!lista(clave, (s) => s < 400)) errores.push(`${clave}: sin caso de éxito`);
  if (!lista(clave, (s) => s >= 400)) errores.push(`${clave}: sin caso de error`);
}

const md = `# Pruebas de API: casos por endpoint (PAS-63)

> Generado por \`tests/api/verificar-cobertura.mjs --escribir\`. No editar a mano: el CI falla si
> no coincide con los controllers y la colección.

Colección: [\`tests/api/passly.postman_collection.json\`](../tests/api/passly.postman_collection.json).
Cómo correrla: [\`tests/api/README.md\`](../tests/api/README.md). El resultado de cada corrida está en el
artefacto \`reporte-newman\` del CI.

**${filas.length} endpoints**, cada uno con al menos un caso de éxito y uno de error.

| Endpoint | Éxito | Error |
|---|---|---|
${filas.map((c) => `| \`${c}\` | ${lista(c, (s) => s < 400)} | ${lista(c, (s) => s >= 400)} |`).join('\n')}

## Fuera de la colección

- **Facturas:** no tienen endpoint. Se generan desde la cola \`orden.pagada\` y las prueban los tests
  de integración de mensajería.
- **\`/mock/pasarela-pago/**\`:** simula al proveedor de pagos externo; se ejercita a través de las
  compras y de \`/api/pagos\`.
`;

if (process.argv.includes('--escribir')) {
  writeFileSync(tabla, md);
} else {
  let actual = '';
  try {
    actual = readFileSync(tabla, 'utf8');
  } catch {
    // Todavía no existe: cuenta como desactualizada.
  }
  if (actual !== md) errores.push('docs/pruebas-de-api.md está desactualizada: correr con --escribir');
}

if (errores.length) {
  console.error(errores.join('\n'));
  process.exit(1);
}
console.log(`${filas.length} endpoints con éxito y error; ${[...casos.values()].reduce((n, m) => n + m.size, 0)} casos distintos.`);
