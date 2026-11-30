// Prueba de carga de Passly (PAS-64). 50 usuarios virtuales durante 5 minutos sobre los tres
// endpoints críticos: cartelera, detalle de evento y validación en la puerta.
// Objetivo: p95 < 500 ms y menos de 1 % de errores (los umbrales hacen fallar la corrida).
//
//   docker run --rm --network host --user "$(id -u)" -v "$PWD/tests/carga:/carga" -v "$PWD/docs/evidencia/k6:/salida" \
//     grafana/k6:1.4.2 run /carga/passly.js
//
// Variables: BASE_URL (default http://localhost:8080), USUARIOS (50), DURACION (5m).
import http from 'k6/http';
import { check, sleep } from 'k6';
import { textSummary } from 'https://jslib.k6.io/k6-summary/0.1.0/index.js';

const BASE = __ENV.BASE_URL || 'http://localhost:8080';
const CLAVE = 'passly1234';
const JSON_H = { 'Content-Type': 'application/json' };

export const options = {
  scenarios: {
    publico: {
      executor: 'constant-vus',
      vus: Number(__ENV.USUARIOS || 50),
      duration: __ENV.DURACION || '5m',
    },
  },
  thresholds: {
    http_req_duration: ['p(95)<500'],
    http_req_failed: ['rate<0.01'],
    'http_req_duration{endpoint:cartelera}': ['p(95)<500'],
    'http_req_duration{endpoint:detalle}': ['p(95)<500'],
    'http_req_duration{endpoint:validacion}': ['p(95)<500'],
  },
  // El setup (login y una compra) no cuenta para las métricas.
  setupTimeout: '60s',
};

function login(email) {
  const r = http.post(`${BASE}/api/auth/login`, JSON.stringify({ email, password: CLAVE }),
    { headers: JSON_H, tags: { endpoint: 'preparacion' } });
  if (r.status !== 200) throw new Error(`login de ${email}: ${r.status}`);
  return r.json('token');
}

// Compra una entrada del primer evento de la cartelera para tener un QR que validar.
export function setup() {
  const cartelera = http.get(`${BASE}/api/eventos?productora=1`, { tags: { endpoint: 'preparacion' } }).json();
  const evento = cartelera[0];
  const comprador = login('comprador@passly.test');
  // La cookie de sesión del carrito es Secure y k6 no la reenvía por http: se manda a mano, y se
  // actualiza después de cada respuesta porque Spring Security rota el id (CLAUDE.md §4.7).
  let sesion = '';
  const pedir = (metodo, ruta, cuerpo, extra = {}) => {
    const headers = { ...JSON_H, Authorization: `Bearer ${comprador}`, ...extra };
    if (sesion) headers.Cookie = `JSESSIONID=${sesion}`;
    const r = http.request(metodo, `${BASE}${ruta}`, cuerpo === null ? null : JSON.stringify(cuerpo),
      { headers, tags: { endpoint: 'preparacion' } });
    if (r.cookies.JSESSIONID && r.cookies.JSESSIONID.length) sesion = r.cookies.JSESSIONID[0].value;
    return r;
  };
  let r = pedir('POST', '/api/ventas/carrito/items', { idTipoEntrada: evento.tiposEntrada[0].id, cantidad: 1 });
  if (r.status !== 200) throw new Error(`carrito: ${r.status}`);
  r = pedir('POST', '/api/ventas/ordenes', {
    tarjeta: { numero: '4242424242424242', titular: 'Carga', vencimiento: '12/30', codigoSeguridad: '123' },
  }, { 'Idempotency-Key': crypto.randomUUID() });
  if (r.status !== 201) throw new Error(`compra: ${r.status} ${r.body}`);
  const tickets = pedir('GET', `/api/tickets/ordenes/${r.json('id')}`, null).json();
  return { idEvento: evento.id, qr: tickets[0].contenidoQr, validador: login('validador@passly.test') };
}

export default function (datos) {
  const cartelera = http.get(`${BASE}/api/eventos`, { tags: { endpoint: 'cartelera' } });
  check(cartelera, { 'cartelera 200': (r) => r.status === 200 });

  const detalle = http.get(`${BASE}/api/eventos/${datos.idEvento}`, { tags: { endpoint: 'detalle' } });
  check(detalle, { 'detalle 200': (r) => r.status === 200 });

  const validacion = http.post(`${BASE}/api/accesos/validaciones`,
    JSON.stringify({ idEvento: datos.idEvento, contenidoQr: datos.qr }),
    { headers: { ...JSON_H, Authorization: `Bearer ${datos.validador}` }, tags: { endpoint: 'validacion' } });
  check(validacion, {
    'validacion 200': (r) => r.status === 200,
    'validacion VALIDO o YA_USADO': (r) => ['VALIDO', 'YA_USADO'].includes(r.json('resultado')),
  });

  // Tiempo de "pensar" de una persona entre pantallas.
  sleep(1);
}

export function handleSummary(datos) {
  // El resumen no guarda los datos del setup: tienen el JWT del validador y el QR.
  delete datos.setup_data;
  return {
    stdout: textSummary(datos, { indent: ' ', enableColors: false }),
    '/salida/resumen.txt': textSummary(datos, { indent: ' ', enableColors: false }),
    '/salida/resumen.json': JSON.stringify(datos, null, 2),
  };
}
