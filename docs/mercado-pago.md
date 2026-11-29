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

## Qué se demuestra

- Una compra con `APRO` queda **aprobada en el sandbox**. Se ve en el panel de Mercado Pago, en la actividad de la cuenta de prueba, con la referencia externa = la Idempotency-Key de la compra.
- Con `OTHE`, la API responde **402** con el mismo ProblemDetail que el mock.
- Si Mercado Pago no contesta o da 5xx, la API responde **503** con el mismo fallback que el mock (PAS-52): timeout de 5 s, circuit breaker y carrito intacto.
- Sin `PASSLY_PAGOS_PROVEEDOR`, todo vuelve a usar el mock.

## Cómo funciona

`ProveedorMercadoPago` hace tres llamadas por cobro, todas dentro de la misma resiliencia:
1. `GET /v1/payment_methods/search`: el medio de pago para el BIN (`master`, `visa`, `debvisa`...).
2. `POST /v1/card_tokens`: tokeniza la tarjeta.
3. `POST /v1/payments`, con `X-Idempotency-Key` = la referencia del cobro. Un reintento no cobra dos veces.

Si la confirmación de la compra falla después de cobrar, la compensación de Ventas hace `POST /v1/payments/{id}/refunds` (devolución total).

**Límite conocido:** en producción, la tarjeta se tokenizaría en el navegador con MercadoPago.js y el número no pasaría por el backend. Para el sandbox alcanza tokenizarla en el servidor, sin cambiar el front.
