# Mercado Pago sandbox (PAS-62)

Mercado Pago es el segundo proveedor de pago. Sirve para mostrar el Port `ProveedorDePago` (ADR-004): el cobro pasa del mock a Mercado Pago cambiando una variable de entorno, sin tocar Ventas.

**El mock sigue siendo el proveedor por defecto.** La demo de G1, los tests y el CI no usan Mercado Pago ni necesitan red ni credenciales.

## Activarlo

1. En [Tus integraciones](https://www.mercadopago.com.ar/developers/panel/app), entrar a la aplicación y copiar las **credenciales de prueba**: el access token y la public key.
2. Agregarlas al `.env`, que no se commitea, o a las variables del deploy:
   ```bash
   PASSLY_PAGOS_PROVEEDOR=mercadopago
   PASSLY_MERCADOPAGO_ACCESS_TOKEN=TEST-...
   PASSLY_MERCADOPAGO_PUBLIC_KEY=TEST-...
   ```
3. Levantar como siempre (`docker compose up`, o `./mvnw spring-boot:run` con esas variables). En el log aparece `Pasarela de pago: Mercado Pago (credenciales de prueba)`.

Si falta alguna de las dos credenciales, el backend **no arranca** y dice cuál falta. Las credenciales nunca se loguean.

Al crear la aplicación en el panel, elegir **Checkout API** y, como tipo de API, **API de Payments**: es la que usa el adapter (`/v1/payments`).

**Pagador.** El sandbox pide un email de pagador. Por defecto es `passly-comprador-prueba@example.com` y se cambia con `PASSLY_MERCADOPAGO_EMAIL_PAGADOR`. Tiene que ser un email común: un `@testuser.com` que no es cuenta de prueba de la aplicación hace que **todo** pago falle con "Invalid users involved" (DEF-021).

## Tarjetas de prueba

Son las del sandbox de Mercado Pago Argentina. Todas vencen `11/30`.

| Tarjeta | Número | CVV |
|---|---|---|
| Mastercard | `5031 7557 3453 0604` | `123` |
| Visa | `4509 9535 6623 3704` | `123` |
| American Express | `3711 803032 57522` | `1234` |
| Visa Débito | `4002 7686 9439 5619` | `123` |

El **nombre del titular** decide el resultado:

| Titular | Resultado en Passly |
|---|---|
| `APRO` | Aprobado: la compra se confirma (201) |
| `OTHE` | Rechazado: **402** "pago rechazado", y el carrito queda intacto |
| `FUND`, `SECU`, `EXPI`, `CALL` | Rechazado (402), por fondos, código de seguridad, vencimiento o autorización |

Passly manda el pago con `binary_mode: true`, así que no existe el estado "pendiente": `CONT` también da 402.

**Con el mock también.** El mock de la pasarela acepta la Mastercard, la Visa y la Amex de esta tabla y responde igual: `APRO` aprueba y cualquier otro titular rechaza (402). Tarda 1,5 s, como el sandbox en un día normal (`PASSLY_PASARELA_MOCK_DEMORA_SANDBOX_MP`). Así el mismo flujo de compra se prueba con cualquiera de los dos proveedores, para cualquier usuario o invitado. Las tarjetas de siempre del mock (`4242…`, `4000…0002`, etc.) no cambian.

## Qué se demuestra

- Una compra con `APRO` queda **aprobada en el sandbox**. Se ve en el panel de Mercado Pago, en la actividad de la cuenta de prueba, con la referencia externa = la Idempotency-Key de la compra.
- Con `OTHE`, la API responde **402** con el mismo ProblemDetail que el mock.
- Si Mercado Pago no contesta o da 5xx, la API responde **503** con el mismo fallback que el mock (PAS-52): timeout de 5 s, circuit breaker y carrito intacto.
- Sin `PASSLY_PAGOS_PROVEEDOR`, todo vuelve a usar el mock.

## Verificado en el sandbox (30/11)

Con credenciales de prueba de una aplicación nueva y la Mastercard de prueba, desde la web (perfil `demo`):

| Titular | Passly | Mercado Pago |
|---|---|---|
| `APRO` | "Compra confirmada", orden creada | pago 1356394955, `approved` / `accredited` |
| `OTHE` | 402 "pago rechazado", el carrito queda intacto | pago 1328956226, `rejected` / `cc_rejected_other_reason` |

## Cómo funciona

`ProveedorMercadoPago` hace tres llamadas por cobro, todas dentro de la misma resiliencia:
1. `GET /v1/payment_methods/search`: el medio de pago para el BIN (`master`, `visa`, `debvisa`...).
2. `POST /v1/card_tokens`: tokeniza la tarjeta.
3. `POST /v1/payments`, con `X-Idempotency-Key` = la referencia del cobro. Un reintento no cobra dos veces.

Si la confirmación de la compra falla después de cobrar, la compensación de Ventas hace `POST /v1/payments/{id}/refunds` (devolución total).

**Timeout.** El cobro tiene el mismo límite que con el mock: 5 s, después 503 con el carrito intacto (PAS-52). El sandbox de Mercado Pago a veces tarda más: el 30/11, el mismo pago aprobado tardó entre 1,5 s y **17,5 s**. Con 5 s, una parte de los pagos aprobados termina en 503. Para una demo con Mercado Pago conviene subirlo en el `.env`:

```bash
PASSLY_PASARELA_TIMEOUT=20s
```

Cambia el límite de la resiliencia y el de cada llamada HTTP a Mercado Pago. El mock y el CI siguen con 5 s.

**Límite conocido: pago aprobado después del timeout.** Si Mercado Pago aprueba un pago después de que Passly cortó por timeout, el pago queda aprobado en Mercado Pago sin una orden en Passly: el comprador ve el 503 y no se emiten entradas. En el sandbox no hay plata real. En producción haría falta conciliar (buscar el pago por `external_reference` y devolverlo o completar la orden); no está implementado.

**Límite conocido: API de Payments.** El panel de Mercado Pago avisa que la API de Payments "será descontinuada pronto" en favor de la API de Orders. Hoy funciona; migrar es cambiar el adapter `ProveedorMercadoPago`, sin tocar Ventas.

**Límite conocido:** en producción, la tarjeta se tokenizaría en el navegador con MercadoPago.js y el número no pasaría por el backend. Para el sandbox alcanza tokenizarla en el servidor, sin cambiar el front.

## Sandbox inestable: `error_pricing` (30/11)

Desde las 13:47 del 30/11, el sandbox empezó a responder `400 error_pricing` (código 10107) a una parte de los pagos. No depende de la tarjeta, del email del pagador, del formato del monto ni de `issuer_id`: el mismo pedido a veces se aprueba y a veces no, también llamando a la API directo sin Passly. Un 400 no crea ningún pago. Con la misma `X-Idempotency-Key`, Mercado Pago repite el 400.

Passly lo muestra como pago rechazado (402, `mp-datos-invalidos`). Mientras el sandbox esté así, conviene usar el proveedor `mock` con las tarjetas de arriba.
