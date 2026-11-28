// Gateway de IA de Passly (PAS-57).
//
// Unico componente que conoce la API key del proveedor. El backend le habla por HTTP en la red
// interna de docker compose (el puerto no se publica en el host). Responsabilidades:
//   - timeout del proveedor (4,5 s, antes que los 5 s del backend);
//   - limite de pedidos por usuario (429);
//   - armar el prompt separando instrucciones de datos (prompt.mjs);
//   - logs sin contenido: solo usuario, resultado y latencia. Nunca la key ni el texto.

import http from 'node:http';
import { PROMPT_DE_SISTEMA, armarMensajeDeUsuario } from './prompt.mjs';

const LIMITES_DE_CAMPO = { nombre: 150, lugar: 200, fechaHora: 40, notas: 500 };
const MAXIMO_CUERPO = 8 * 1024;

export function crearGateway({
  proveedor,
  timeoutMs = 4500,
  limitePorMinuto = 10,
  ahora = () => Date.now(),
  log = (linea) => console.log(JSON.stringify(linea)),
} = {}) {
  const pedidosPorUsuario = new Map();

  function superaElLimite(usuario) {
    const desde = ahora() - 60_000;
    const recientes = (pedidosPorUsuario.get(usuario) ?? []).filter((t) => t > desde);
    if (recientes.length >= limitePorMinuto) {
      pedidosPorUsuario.set(usuario, recientes);
      return true;
    }
    recientes.push(ahora());
    pedidosPorUsuario.set(usuario, recientes);
    return false;
  }

  function responder(res, estado, cuerpo) {
    const json = JSON.stringify(cuerpo);
    res.writeHead(estado, { 'content-type': 'application/json; charset=utf-8' });
    res.end(json);
  }

  function leerJson(req) {
    return new Promise((resolve, reject) => {
      let tamanio = 0;
      const partes = [];
      req.on('data', (parte) => {
        tamanio += parte.length;
        if (tamanio > MAXIMO_CUERPO) {
          reject(new Error('cuerpo demasiado grande'));
          req.destroy();
          return;
        }
        partes.push(parte);
      });
      req.on('end', () => {
        try {
          resolve(JSON.parse(Buffer.concat(partes).toString('utf8')));
        } catch {
          reject(new Error('JSON invalido'));
        }
      });
      req.on('error', reject);
    });
  }

  function datosValidos(datos) {
    if (!datos || typeof datos !== 'object') return false;
    if (typeof datos.nombre !== 'string' || !datos.nombre.trim()) return false;
    return Object.entries(LIMITES_DE_CAMPO).every(([campo, maximo]) => {
      const valor = datos[campo] ?? '';
      return typeof valor === 'string' && valor.length <= maximo;
    });
  }

  async function descripciones(req, res) {
    const inicio = ahora();
    const usuario = req.headers['x-usuario-id'];
    const registrar = (resultado) => log({ ruta: '/v1/descripciones', usuario, resultado, ms: ahora() - inicio });

    if (!usuario) {
      registrar('sin_usuario');
      return responder(res, 400, { error: 'falta_usuario' });
    }
    let datos;
    try {
      datos = await leerJson(req);
    } catch {
      registrar('cuerpo_invalido');
      return responder(res, 400, { error: 'cuerpo_invalido' });
    }
    if (!datosValidos(datos)) {
      registrar('datos_invalidos');
      return responder(res, 400, { error: 'datos_invalidos' });
    }
    if (superaElLimite(usuario)) {
      registrar('limite');
      return responder(res, 429, { error: 'limite', detalle: 'Demasiados pedidos por minuto' });
    }
    if (!proveedor) {
      registrar('sin_proveedor');
      return responder(res, 503, { error: 'sin_proveedor', detalle: 'No hay un proveedor de IA configurado' });
    }
    try {
      const signal = AbortSignal.timeout(timeoutMs);
      // La carrera contra el timeout no depende de que el proveedor respete la signal: aunque
      // ignorara el corte, el gateway contesta a tiempo y no deja la conexion del backend colgada.
      const corte = new Promise((_, reject) => {
        signal.addEventListener('abort', () => reject(signal.reason), { once: true });
      });
      const descripcion = await Promise.race([
        proveedor.generar({ sistema: PROMPT_DE_SISTEMA, usuario: armarMensajeDeUsuario(datos), signal }),
        corte,
      ]);
      registrar('ok');
      return responder(res, 200, { descripcion });
    } catch (error) {
      const porTiempo = error?.name === 'TimeoutError' || error?.name === 'AbortError';
      registrar(porTiempo ? 'timeout' : 'error_proveedor');
      return responder(res, porTiempo ? 504 : 502, { error: porTiempo ? 'timeout' : 'error_proveedor' });
    }
  }

  return http.createServer((req, res) => {
    if (req.method === 'GET' && req.url === '/salud') {
      return responder(res, 200, { estado: 'ok', proveedor: proveedor ? proveedor.nombre : 'sin_configurar' });
    }
    if (req.method === 'POST' && req.url === '/v1/descripciones') {
      return descripciones(req, res);
    }
    return responder(res, 404, { error: 'no_encontrado' });
  });
}
