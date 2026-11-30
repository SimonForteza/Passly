# ADR-011: Outbox transaccional para la mensajería

- Estado: Aceptado (reemplaza el envío `AFTER_COMMIT` de ADR-008)
- Fecha: 2026-11-28
- Responsables: Equipo Passly (implementación: PAS-51)
- Alcance: módulo `mensajeria`; lo usan `ventas` (`orden.pagada`) y `tickets` (`ticket.emitido`)
- Tipo: Patrón de integración (Transactional Outbox)

## Contexto

Hasta PAS-51, la orden pagada se publicaba en Artemis después del commit
(`@TransactionalEventListener(AFTER_COMMIT)`). Si el broker estaba caído en ese momento, el mensaje
se perdía y solo quedaba un log. La consigna del 30/11 exige que **con el broker apagado no se
pierdan mensajes**, y además pide el tópico `ticket.emitido` con dos suscriptores.

## Fuerzas y restricciones

- Escribir en la base y en el broker no puede ser atómico sin una transacción distribuida (XA).
- La compra no puede fallar porque el broker esté caído.
- Una compra revertida no puede anunciarse.

## Alternativas consideradas

### Transacción XA entre Postgres y Artemis

Atómica, pero pesada de configurar, lenta y frágil. Descartada.

### Event Publication Registry de Spring Modulith

Resuelve lo mismo para eventos en proceso, pero el destino es JMS, con cola y tópico, y nos
convenía controlar el formato del mensaje y los reintentos.

### Seguir con `AFTER_COMMIT`

Es lo que había, y pierde mensajes con el broker caído. Descartada.

## Decisión

1. `Outbox.registrar` inserta el evento en `mensajeria.outbox` **dentro de la misma transacción**
   que la compra (`Propagation.MANDATORY`: falla si no hay transacción). Si la compra se revierte,
   el evento también.
2. `DespachadorDeEventos` (`@Scheduled`, cada 2 s) toma los pendientes con
   `FOR UPDATE SKIP LOCKED`, los envía en una sesión JMS transaccional y recién después los marca
   como publicados. Si el envío falla, reintenta con espera creciente (hasta 60 s).
3. Destinos: la cola `orden.pagada` (Facturación) y el tópico `ticket.emitido`, con suscripciones
   durables de Accesos (precarga la huella del QR) y Notificaciones (mail con las entradas).
4. Entrega **al menos una vez**: si el proceso cae entre el commit JMS y el de Postgres, el mensaje
   se repite. Cada consumidor deduplica en la base (`ON CONFLICT`).

## Consecuencias positivas

- Con el broker apagado la compra se confirma y los mensajes salen al volver.
- No hay atomicidad distribuida: todo se apoya en la transacción local (ADR-001).
- El tópico transporta huellas de los QR, no los QR que habilitan el ingreso.

## Consecuencias negativas

- Hasta 2 s de demora extra en publicar.
- Duplicados posibles: cada consumidor tiene que ser idempotente.
- Una tabla más que crece; los publicados se vacían (`cuerpo = ''`) pero no se borran.

## Evidencia en el repositorio

- `mensajeria/Outbox.java`, `mensajeria/internal/DespachadorDeEventos.java`.
- Llamados en `ConfirmacionDeCompra` y `TicketServiceImpl.emitirTickets`.
- `MensajeriaOutboxIntegrationTest`: `rollbackDescartaLosDosEventosYLosTickets`,
  `compraSobreviveCaidaDelBrokerLosSuscriptoresConservanElMensajeYElCorreoReintenta` y
  `errorDelSuscriptorVaADlqYSePuedeRedirigirTrasLaRecuperacion`. `ArtemisContainerIntegrationTest`.
- `docs/mensajeria.md` (guion de la demo con el broker apagado).

## Criterio de revisión

Revisar si se escala a varias instancias del backend (el `SKIP LOCKED` ya lo permite) o si el
volumen hace necesario purgar la tabla.
