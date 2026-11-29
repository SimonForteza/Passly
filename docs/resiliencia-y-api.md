# Resiliencia y API REST (PAS-52)

Requisitos del eje C (integración) del 30/11: timeout de 5 s con fallback, reintento acotado,
circuit breaker, Idempotency-Key, ETag → 412 y Problem Details en toda la API.

## 1. Pasarela de pago: timeout de 5 s, reintento, circuit breaker y fallback

`pagos.internal.ResilienciaDePasarela` envuelve cada llamada HTTP a la pasarela con
Resilience4j, en este orden (de afuera hacia adentro):

| Capa | Configuración | Por qué |
|---|---|---|
| Retry | 2 intentos, 300 ms entre uno y otro, **solo ante fallas rápidas** (conexión rechazada o 5xx) | Esas fallas garantizan que el cobro no se procesó. **Nunca se reintenta un timeout**: no sabemos si del otro lado se cobró, y la espera pasaría de los 5 s prometidos. |
| Circuit breaker | ventana de 20 llamadas, mínimo 10, se abre con 50 % de fallas, abierto 20 s | Con la pasarela caída, el comprador recibe el fallback en el acto en vez de esperar 5 s cada vez. Un rechazo de tarjeta **no** es una falla: llega como 200 `DECLINED`. Las reversiones tienen su propio circuito, para poder compensar aunque el de cobros esté abierto. |
| TimeLimiter | **5 s**, cancela el hilo | El límite que pide la cátedra. |
| Pool acotado | 4 a 16 hilos, cola de 32 | Si todo está lento, no se acumulan hilos: el excedente recibe el fallback. El `RestClient` además tiene read timeout de 5 s, así que ningún hilo queda colgado. |

**Fallback:** `PasarelaDePagoNoDisponibleException` con su motivo (`TIMEOUT`, `CIRCUITO_ABIERTO`,
`CAIDA`, `SATURADA`). Ventas responde:

```http
HTTP/1.1 503 Service Unavailable
Retry-After: 30
Content-Type: application/problem+json

{ "title": "Pago no disponible", "status": 503,
  "detail": "La pasarela de pago no respondió a tiempo. No se registró ninguna compra y tu carrito sigue intacto. Probá de nuevo en unos minutos.",
  "motivo": "TIMEOUT", "carritoIntacto": true }
```

El cobro ocurre antes de tocar la base, así que no hay orden, el cupo no se descuenta y el
carrito queda igual. La app web muestra el `detail` y habilita **Reintentar pago**.

**Modo lento del mock (para la demo):** la tarjeta `4000000000000051` tarda 8 s
(`passly.pagos.mock.demora-lenta`). Con `PASSLY_PASARELA_MOCK_SIEMPRE_LENTA=true` tardan todas,
lo que sirve para abrir el circuito.

**Deuda declarada:** ante un timeout no sabemos si la pasarela cobró. En el mock no pasa (no
persiste nada), pero con un proveedor real haría falta conciliar por la referencia, que ahora es
la propia Idempotency-Key.

## 2. AFIP: timeout de 5 s y circuit breaker

`facturacion.internal.soap.ClienteAfipSoap`:

- **Timeout:** TimeLimiter de 5 s, más timeouts de conexión (2 s) y de lectura (5 s) en el
  transporte. Antes no había ninguno, y un AFIP colgado dejaba colgado el hilo del listener JMS.
- **Circuit breaker:** misma configuración que la pasarela. Un rechazo fiscal (CUIT inválido) no
  cuenta como falla.
- **Reintento acotado: lo hace la cola.** `orden.pagada` se entrega 3 veces con 5 s entre una y
  otra y después va a la DLQ (`infra/artemis/broker.xml`). No se agrega un reintento adentro del
  cliente: multiplicaría los pedidos a AFIP sin ganar nada.
- **Fallback:** `ClienteAfip.NoDisponible`. La compra ya está confirmada y el comprador no se
  entera; la factura se revierte y el mensaje vuelve a la cola.

El mock de AFIP ya tiene modo lento: `AFIP_MOCK_MODO=lento` (PAS-50).

## 3. Idempotency-Key en `POST /api/ventas/ordenes`

El header es **obligatorio** y es un UUID que genera el cliente por cada intento de pago.

| Caso | Respuesta |
|---|---|
| Clave nueva | Se cobra y se crea la orden: `201`. |
| La misma clave, el mismo pedido, ya confirmado | **La misma orden, el mismo `201` y el mismo `Location`**, sin cobrar de nuevo (aunque el carrito ya esté vacío). |
| La misma clave con otra tarjeta, o de otro comprador | `409` |
| La misma clave mientras la primera sigue en curso | `409` |
| Sin header / no es UUID | `400` |

Se reusa la tabla `ventas.intento_compra` de la compra como invitado. El intento queda
`CONFIRMADO` con el id de la orden **en la misma transacción** que la orden. Si falla antes de
cobrar o el cobro se revierte, queda `FALLIDO` y el comprador reintenta con una clave nueva. La
huella del pedido es un SHA-256 de clave + tarjeta, sin el código de seguridad: con eso no se
puede reconstruir el número.

La app web genera la clave con `crypto.randomUUID()` y la conserva **solo** si el intento se
quedó sin respuesta (red caída). Con cualquier respuesta del backend, el próximo intento usa una
clave nueva.

## 4. ETag e `If-Match` en eventos

- `GET /api/eventos/{id}` responde `ETag` con la revisión del evento y `Cache-Control: no-cache`.
  Con `If-None-Match` igual, `304`.
- La revisión combina el `@Version` del evento (nuevo, migración `V4`) con el de cada tipo de
  entrada: cambia si se edita el evento, se sube la portada, cambia el estado o se toca un tipo de
  entrada. También viaja en el cuerpo como `revision`.
- `PUT /api/eventos/{id}` con `If-Match`: si la revisión ya no es la vigente, **412** y el cambio
  ajeno no se pisa. Sin `If-Match` (o con `*`) se edita igual, por compatibilidad. La app web
  siempre lo manda.
- Si dos ediciones con el mismo ETag llegan exactamente a la vez, la segunda choca con el
  `@Version` y da 409.

## 5. Problem Details (RFC 9457)

- Cada módulo ya mapeaba sus excepciones con `ProblemDetail`.
- **Lo que nadie manejaba** cae en `seguridad.internal.ErroresNoManejados`: 500 con un `codigo`
  que también queda en el log junto con la excepción, y nunca la traza.
- **`/error`** (404 de ruta inexistente, 405, JSON mal formado, parámetro inválido, 415) responde
  en ProblemDetail: `seguridad.internal.ErroresComoProblemDetail`.
- El **403** de un `@PreAuthorize` sale en ProblemDetail, igual que el 401.
- Un header obligatorio faltante da **400** (antes daba 401 por un handler viejo).
- `server.error.include-stacktrace: never`.
- No se usa `spring.mvc.problemdetails.enabled`: su handler tiene `@Order(0)` y les ganaría a
  los advices de cada módulo (se perdería el mapa `errores` de los 400 de validación, que usa la
  app web).

## Cómo se demuestra

`docs/http/16-resiliencia-y-api.http`, en orden: pasarela lenta (503 a los 5 s, con el carrito
intacto), Idempotency-Key repetida (la misma orden), ETag viejo (412) y 404 en ProblemDetail.

Tests automatizados:

| Caso | Test |
|---|---|
| Pasarela lenta → fallback, carrito intacto | `ConfirmarCompraTest.pasarelaLentaCortaPorTimeoutConFallbackYCarritoIntacto` |
| Timeout sin reintento, reintento acotado, circuito abierto | `ResilienciaDePasarelaTest` |
| La misma Idempotency-Key → una orden y la misma respuesta | `ConfirmarCompraTest.laMismaIdempotencyKeyDosVeces…`, `…ConOtraTarjetaDa409`, `confirmarSinIdempotencyKeyDa400`, `VentaServiceImplTest` |
| ETag viejo → 412 | `ConcurrenciaOptimistaDeEventoTest` |
| Problem Details | `ProblemDetailsTest`, `ErroresNoManejadosTest` |
