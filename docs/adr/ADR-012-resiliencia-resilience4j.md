# ADR-012: Resiliencia con Resilience4j ante proveedores externos

- Estado: Aceptado
- Fecha: 2026-11-29
- Responsables: Equipo Passly (implementación: PAS-52)
- Alcance: `pagos` (`ResilienciaDePasarela`) y `facturacion` (`ClienteAfipSoap`)
- Tipo: Patrones de estabilidad (Timeout, Retry, Circuit Breaker, Fallback, Bulkhead)

## Contexto

La compra depende de la pasarela de pago y la factura de AFIP. La consigna del 30/11 pide un
**timeout de 5 s con fallback**: si un externo se cuelga, el sistema no puede quedar colgado ni
cobrar dos veces.

## Fuerzas y restricciones

- Ante un timeout no se sabe si la pasarela cobró: reintentar podría cobrar dos veces.
- Con la pasarela caída, esperar 5 s en cada compra empeora todo.
- El starter de Resilience4j para Spring Boot está hecho para Boot 3, y el proyecto usa Boot 4.

## Alternativas consideradas

### Solo timeouts en el `RestClient`

Corta la espera, pero no evita martillar a un proveedor caído ni acota los hilos.

### Spring Retry / starter de Resilience4j

El starter no es compatible con Boot 4 y Spring Retry no trae circuit breaker.

## Decisión

Los módulos core de Resilience4j armados a mano en un solo lugar por proveedor.

| Capa | Pasarela de pago | AFIP |
|---|---|---|
| Retry | 2 intentos, solo ante fallas rápidas (conexión rechazada o 5xx). Nunca ante un timeout | Lo hace la cola: 3 entregas y DLQ |
| Circuit breaker | Ventana de 20, mínimo 10, se abre con 50 % de fallas, 20 s abierto. Uno para cobros y otro para reversiones | Misma ventana y umbral, 30 s abierto; un rechazo fiscal no cuenta |
| TimeLimiter | 5 s, cancela el hilo | 5 s, más conexión 2 s y lectura 5 s |
| Pool acotado | 4 a 16 hilos, cola de 32 | 4 hilos |

**Fallback:** `PasarelaDePagoNoDisponibleException` con su motivo (`TIMEOUT`, `CIRCUITO_ABIERTO`,
`CAIDA`, `SATURADA`). Ventas responde 503 con `Retry-After` y el carrito intacto, porque el cobro
ocurre antes de tocar la base. En AFIP, el fallback es devolver el mensaje a la cola.

## Consecuencias positivas

- Ninguna compra espera más de 5 s por la pasarela, y con el circuito abierto falla en el acto.
- Las reversiones tienen su propio circuito: se puede compensar aunque los cobros estén cortados.
- La Idempotency-Key (PAS-52) cubre el reintento manual del comprador.

## Consecuencias negativas

- Ante un timeout no se sabe si la pasarela cobró: con un proveedor real hace falta conciliar por
  la referencia (deuda declarada en `docs/resiliencia-y-api.md`).
- Configuración a mano: hay que mantenerla al actualizar Resilience4j.

## Evidencia en el repositorio

- `pagos/internal/ResilienciaDePasarela.java`, `facturacion/internal/soap/ClienteAfipSoap.java`.
- `ResilienciaDePasarelaTest`, `ConfirmarCompraTest.pasarelaLentaCortaPorTimeoutConFallbackYCarritoIntacto`,
  `MensajeriaIntegrationTest.faultTecnicoRevierteLaFacturaYTerminaEnDlq`.
- `docs/resiliencia-y-api.md`, `docs/http/16-resiliencia-y-api.http`.

## Criterio de revisión

Revisar al pasar a un proveedor de pago real (conciliación por referencia) o si el starter de
Resilience4j soporta Boot 4.
