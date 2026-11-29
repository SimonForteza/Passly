# Seguridad, eje D (PAS-53)

Lo que la cátedra prueba en vivo y dónde está cada cosa. Los JWT inválidos (payload modificado,
otra firma, `alg: none`, vencido) ya los cubría `AutenticacionJwtTest` (PAS-33).

## 1. Rate limiting del login: 429

`POST /api/auth/login` cuenta los **intentos fallidos** (`seguridad.internal.LimitadorDeLogin`):

| Ventana | Límite | Contra qué |
|---|---|---|
| IP + email | 5 fallas en 15 min | fuerza bruta contra una cuenta |
| IP | 30 fallas en 15 min | una IP que prueba muchas cuentas (credential stuffing) |

- Superado el límite: **429** en ProblemDetail, con `Retry-After` (segundos) y
  `reintentarEnSegundos`.
- Mientras dura el bloqueo, **ni la contraseña correcta entra**: si se verificara igual, el
  atacante seguiría probando y solo cambiaría el código de la respuesta.
- Un login correcto borra las fallas de esa cuenta desde esa IP.
- Los logins correctos no cuentan, así que el E2E o un aula con la misma IP pública no se
  bloquean.
- Se configura con `PASSLY_LOGIN_INTENTOS_POR_CUENTA`, `PASSLY_LOGIN_INTENTOS_POR_IP` y
  `PASSLY_LOGIN_VENTANA`.

Límites conocidos:
- Vive en memoria: alcanza para una sola instancia del backend; con varias haría falta Redis.
- En producción la IP sale del `X-Forwarded-For` del proxy (`forward-headers-strategy`). En el
  Compose de demo todas las IPs llegan como la del nginx, así que el límite por IP es compartido.

Demo: `docs/http/17-seguridad-eje-d.http`, paso 1.

## 2. Headers de seguridad

**API** (`ConfiguracionDeSeguridad`), en cada respuesta:

| Header | Valor |
|---|---|
| `Content-Security-Policy` | `default-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'` (la API solo devuelve JSON e imágenes) |
| `Strict-Transport-Security` | `max-age=31536000; includeSubDomains` (solo por HTTPS) |
| `X-Content-Type-Options` | `nosniff` |
| `X-Frame-Options` | `DENY` |
| `Referrer-Policy` | `no-referrer` |
| `Cache-Control` | `no-cache, no-store, max-age=0, must-revalidate` |

**App web** (`frontend/security-headers.conf`, en el nginx):
- Los mismos headers.
- Una CSP para la SPA:
  - scripts solo propios;
  - estilos propios y Google Fonts;
  - imágenes propias, `data:`, `blob:` y `https:` (el logo de la productora es una URL externa);
  - `connect-src 'self'`;
  - `frame-ancestors 'none'`.
- `Permissions-Policy` (cámara solo para el validador de QR).
- `server_tokens off`.

Para verificarlo:
```bash
curl -sI http://localhost:3000/ | grep -iE 'content-security|strict-transport|nosniff|x-frame|referrer|permissions'
curl -sI http://localhost:8080/api/eventos | grep -iE 'content-security|nosniff|x-frame|referrer'
```

## 3. CORS y cookie

- **CORS:** un único origen (`PASSLY_WEB_ORIGEN`), con credenciales. Si el origen tiene un `*`, el
  backend **no arranca**. Un `Origin` ajeno recibe 403 y ningún `Access-Control-Allow-Origin`.
- **Cookie `JSESSIONID`** (la del carrito):
  - `HttpOnly`.
  - `Secure`, también fuera de producción (los navegadores la aceptan en `http://localhost`).
    `PASSLY_COOKIE_SEGURA=false` solo para probar con un cliente que no la reenvíe por HTTP.
  - `SameSite=Lax`; en producción `None`, porque el front está en otro origen.
- La identidad no viaja en la cookie sino en `Authorization: Bearer`. Por eso CSRF sigue
  apagado: un formulario de otro sitio no puede mandar ese header.

## 4. Autorización: BOLA, BFLA y mass assignment

Regla: un recurso ajeno da **403 o 404, nunca el dato**. El 404 se usa donde decir "existe"
ya filtra información: órdenes de otro comprador, borradores ajenos, invitaciones de otra
productora.

**Arreglado en esta tarea:**
- `GET /api/usuarios/{id}`: cualquier cuenta autenticada podía recorrer los ids y leer el email,
  el nombre y el rol de todas. Ahora es solo el propio usuario o un ADMIN (403).
- `POST /api/pagos` y `POST /api/pagos/{id}/reversion`: cualquier cuenta podía **revertir el pago
  de otro** (BOLA) o cobrar sin comprar (BFLA). Ahora son solo para ADMIN. Las compras no los
  usan: Ventas llama a `PagoService` en proceso.
- `logoUrl` de la productora: solo `http(s)://`. Un `javascript:` da 400.

**Verificado** (`PruebasDeSeguridadTest`):

| Caso | Resultado |
|---|---|
| Orden, tickets e historial de otro comprador | 404 / lista vacía / 403 |
| Perfil de otro usuario | 403 |
| Padrón, borradores, eventos e invitaciones de otra productora | 403 |
| Editar, publicar, cancelar, ampliar cupo o borrar la portada de un evento ajeno | 403 |
| Una invitación ajena pedida "colando" el id de la productora propia | 404 |
| Validar entradas en la puerta de un evento ajeno | 403 |
| Comprador → operaciones de organizador o de ADMIN (BFLA) | 403 |
| Organizador → listar usuarios o crear un ADMIN | 403 |
| Alta pública con `rol: ADMIN` | 401, y la cuenta no se crea |
| Alta con `id`, `activo` o `passwordHash` de más | se ignoran |
| Evento con `estado: PUBLICADO`, `id` o `cupoDisponible: 0` de más | queda BORRADOR, con cupo completo |
| Edición con `estado` o `idProductora` de más | no cambian |
| Carrito con `precio` o `total` del cliente | se usa el precio del evento |

No hay endpoint de facturas por id: se ven solo dentro de la orden, que ya está acotada a su
comprador.

## 5. Inyección

- **SQL:** todo pasa por JPA o `JdbcTemplate` con parámetros; no hay SQL armado concatenando
  strings.
  - Tests: `' OR '1'='1` en el login da 401.
  - `?productora=1 OR 1=1` da 400.
  - Un nombre de evento `'); DROP TABLE ...; --` se guarda y se devuelve como texto, y la tabla
    sigue ahí.
- **XSS:** la API guarda el texto tal cual y lo devuelve como JSON, con `nosniff` y la CSP. React
  escapa al pintar, y no hay `dangerouslySetInnerHTML`.
  - Test: `<script>` e `<img onerror>` en el nombre vuelven idénticos como dato JSON.

## 6. Logs

Auditados:
- No se loguean contraseñas, JWT, el token de la orden invitada, el token de invitación ni datos
  de tarjeta.
- Los tokens de invitación y de orden invitada viajan en el **fragmento** de la URL (`#token`).
  El navegador nunca lo manda al servidor, así que tampoco aparecen en el access log del nginx.
- `show-sql` imprime las consultas con `?`, sin los valores.
- El 500 genérico loguea método, ruta y excepción, nunca headers ni cuerpo.

Test: `PruebasDeSeguridadTest.losLogsNoTienenContraseniasTokensNiTarjetas` captura la salida
de un login fallido, uno correcto, un JWT válido y uno adulterado, y una compra como invitado.
Verifica que no aparezca ninguno de esos secretos.
