# Integraciones de Passly — arquitectura SOA y clasificación síncrona / asíncrona

> Entregable del Checkpoint 2 (PAS-27), **actualizado el 29/11/2026 (PAS-65)** sobre `develop`.
> Todas las integraciones de la tabla están implementadas y se contrastaron con el código. Las
> decisiones detrás de cada una están en los ADR (008 y 010 a 014).

## 1. Forma del sistema

Passly es **un backend modular y dos clientes**, más un broker de mensajería, un gateway de IA y
tres sistemas externos:

- **Backend.** Un único artefacto Spring Boot con doce módulos (`usuarios`, `productoras`,
  `eventos`, `ventas`, `pagos`, `tickets`, `accesos`, `notificaciones`, `facturacion`, `asistente`,
  `mensajeria` y `seguridad`). Spring Modulith verifica sus fronteras en cada build. Adentro, los
  módulos se llaman **en proceso** por sus interfaces públicas; entre procesos se usa **REST**,
  **SOAP**, **JMS**, **SMTP** o **HTTP** hacia el gateway de IA.
- **Clientes.** La app web (React + Vite) para comprador, organizador y validador (`/validar`), y
  la app móvil del validador (React Native), que usa los mismos endpoints.
- **Broker.** ActiveMQ Artemis con la cola `orden.pagada`, el tópico `ticket.emitido` y la `DLQ`.
  Los mensajes salen de un **outbox** en la base (ADR-011).
- **Externos.** La pasarela de pago (mock propio o Mercado Pago sandbox), AFIP (SOAP con WSDL,
  contra un mock con TLS), un servidor SMTP (Mailpit en desarrollo) y el proveedor del modelo de
  IA, al que solo le habla `ia-gateway/`.

## 2. Diagrama de integración

![Diagrama SOA de Passly](diagramas/integracion-soa.png)

La fuente editable es [`diagramas/integracion-soa.mmd`](diagramas/integracion-soa.mmd)
(Mermaid). El PNG y el SVG se regeneran desde ese archivo con el comando de su encabezado.
Nunca se editan a mano.

**Cómo leerlo:** línea negra gruesa, integración entre procesos; línea gris fina, llamada en proceso
verificada por Spring Modulith; cilindro, cola punto a punto; hexágono, tópico; "misma TX", la
llamada se une a la transacción de la compra.

## 3. Inventario de integraciones

### 3.1 Entre procesos: clientes, broker y externos

| # | Origen → Destino | Canal | Sync / Async | Estado | Justificación |
|---|---|---|---|---|---|
| E1 | App web → backend (`/api/**`) | REST/JSON, JWT Bearer, cookie de sesión del carrito, CORS | **Síncrona** | Implementada | El usuario espera la respuesta en pantalla. |
| E2 | Validador (web `/validar` y app móvil) → Accesos | REST/JSON, `@PreAuthorize` + membresía | **Síncrona** | Implementada (PAS-31; app móvil 16/11) | En la puerta hace falta un "pasa / no pasa" inmediato, y el uso único es atómico. |
| E3 | Pagos → pasarela de pago | REST saliente (`RestClient`), detrás del Port `ProveedorDePago`: mock o Mercado Pago sandbox | **Síncrona**, con timeout de 5 s, reintento acotado y circuit breaker | Implementada (PAS-7, PAS-29, PAS-52, PAS-62) | Sin cobro aprobado no se emite la entrada. Queda **fuera** de la transacción (§5). ADR-004 y ADR-012. |
| E4 | Ventas → Facturación | **Cola JMS** `orden.pagada`, publicada desde el outbox | **Asíncrona** | Implementada (PAS-32, PAS-51) | Facturar no condiciona la venta. Un solo consumidor, porque una orden no se factura dos veces (§4). ADR-008 y ADR-011. |
| E5 | Facturación → AFIP | SOAP / WSDL (Spring WS + JAXB), TLS | **Síncrona** dentro del consumidor de la cola, con timeout de 5 s y circuit breaker | Implementada (PAS-50) | AFIP devuelve el CAE en la misma respuesta. Fault de negocio → factura `RECHAZADA`; falla técnica → reintento y DLQ. Sin DTD (XXE). ADR-010. |
| E6 | Tickets → Notificaciones + Accesos | **Tópico JMS** `ticket.emitido`, publicado desde el outbox, suscripciones durables | **Asíncrona** | Implementada (PAS-51) | Dos interesados independientes en el mismo hecho: Notificaciones manda el mail con los QR (HU-13) y Accesos precarga la huella del QR (§4). |
| E7 | Notificaciones → servidor SMTP | SMTP desde un worker `@Scheduled` | **Asíncrona** | Implementada | El correo se guarda en `notificaciones.correo` en la transacción que lo origina y sale después, con reintento. |
| E8 | Asistente → `ia-gateway` → proveedor del modelo | HTTP interno (5 s) y HTTPS al proveedor (4,5 s) | **Síncrona**, con fallback | Implementada (PAS-57) | El organizador espera la sugerencia; si no llega, escribe la descripción a mano. La API key vive solo en el gateway. ADR-013. |

### 3.2 En proceso, entre módulos del backend

Todas son **síncronas**: llamadas Java a la interfaz pública del módulo destino, con
dependencias declaradas en el `package-info.java` de cada módulo y verificadas por
`EstructuraDeModulosTest`. Si un módulo importa el `internal` de otro o usa una dependencia no
declarada, **el build falla**.

| # | Origen → Destino | Para qué | Estado | Justificación de que sea síncrona |
|---|---|---|---|---|
| I1 | Ventas → Eventos | Consultar disponibilidad y precio; `descontarCupo` | Implementada (PAS-8) | El descuento de cupo y el alta de la orden tienen que confirmarse juntos: comparten la transacción (propagación `REQUIRED`). |
| I2 | Ventas → Usuarios | Datos del comprador en la orden | Implementada (PAS-8) | Lectura necesaria para armar la orden. Sin efectos a diferir. |
| I3 | Ventas → Tickets | Emitir un ticket con QR firmado por unidad | Implementada (PAS-20) | Una orden confirmada sin sus tickets sería un estado inválido. Se emiten en la **misma** transacción. |
| I4 | Ventas → Pagos | Cobrar y revertir, detrás del puerto `PasarelaDePago` (`PasarelaDePagoReal`) | Implementada (PAS-29) | El resultado del cobro decide si se confirma la compra. |
| I5 | Ventas → Notificaciones | Encolar el correo de la orden invitada y el aviso de cancelación (`AvisoDeCancelacion`, PAS-54) | Implementada (18/10, PAS-54) | Es un `INSERT` en la misma transacción, así que el correo existe si y solo si la compra se confirmó. El envío real es asíncrono (E7). |
| I6 | Eventos → Productoras | ¿Quién opera puede gestionar esta productora? Nombre comercial para la cartelera | Implementada (PAS-13) | Es una verificación de autorización: tiene que responder antes de dejar crear, editar o publicar. |
| I7 | Productoras → Usuarios | Identidad y rol global al incorporar o invitar un miembro | Implementada (PAS-13) | Invariante que se verifica una sola vez, en el alta del miembro. |
| I8 | Productoras → Notificaciones | Encolar el correo de invitación | Implementada (18/10) | Igual que I5: un registro transaccional y un envío asíncrono. |
| I9 | Accesos → Tickets / Eventos / Productoras | Verificar la firma, la pertenencia del ticket a la productora del validador y el uso único atómico | Implementada (PAS-31) | Tiene que contestar en el acto (E2). |
| I11 | Ventas / Tickets → Mensajería | Registrar `orden.pagada` y `ticket.emitido` en el outbox | Implementada (PAS-51) | Es un `INSERT` en la misma transacción de la compra: el mensaje existe si y solo si la compra se confirmó (ADR-011). |
| I12 | Eventos → Ventas (evento de dominio) | `EventoCancelado`: Ventas avisa a los compradores | Implementada (PAS-54) | Evento en proceso y no una llamada, porque Ventas ya depende de Eventos y se formaría un ciclo. |
| I10 | Seguridad → Usuarios | Autenticar contra `usuarios :: autenticacion` (`CredencialDTO`) | Implementada (PAS-6) | Cada request se autentica antes de ejecutarse. |

**Facturación no depende de Ventas en el grafo de módulos** (`allowedDependencies = {}`). La
dependencia de negocio existe, pero es asíncrona (E4) y no se traduce en una arista Java: el
consumidor deserializa el JSON a un `record` propio y no importa ninguna clase de `ventas`.

## 4. Por qué cola y no tópico, y por qué tópico y no cola

> Este apartado está escrito para leerse en voz alta en la defensa.

**`orden.pagada` es una cola** porque responde a la pregunta *"¿quién tiene que hacer este
trabajo?"*, y la respuesta es **uno solo**. Una orden pagada se factura exactamente una vez. En
una cola punto a punto, cada mensaje lo consume **un único** receptor, aunque haya varias
instancias de Facturación escuchando para repartirse la carga. Si fuera un tópico, cada
suscriptor recibiría su propia copia, y dos instancias de Facturación emitirían dos facturas
por la misma venta. Además, la cola es **durable**: si Facturación está caída, los mensajes se
acumulan y se procesan cuando vuelve. Eso es exactamente lo que se quiere de un trabajo que
*tiene* que hacerse aunque se haga tarde.

**`ticket.emitido` es un tópico** porque responde a otra pregunta: *"¿quién quiere enterarse
de que esto pasó?"*. La respuesta es **varios, que no se conocen entre sí**: Notificaciones
manda la entrada por mail, Accesos precarga lo necesario para validar en puerta y, más
adelante, las métricas del organizador. Cada uno hace algo distinto con el mismo hecho. Con un
tópico, Tickets publica **una vez** y no sabe quién escucha. Sumar un suscriptor nuevo no toca
a Tickets ni a los demás. Con una cola, los suscriptores competirían por el mensaje: si
Notificaciones se lo llevara, Accesos nunca se enteraría.

**La regla en una frase:** cola cuando el mensaje es una **orden de trabajo** que debe hacerse
una vez; tópico cuando es un **aviso de un hecho** que interesa a varios.

## 5. Por qué la factura sale por cola y el cobro queda fuera de la transacción

La compra tiene un límite transaccional declarativo (`ConfirmacionDeCompra.confirmar`):
descontar cupo, registrar la orden, emitir los tickets y, en la compra como invitado, encolar el
correo con el enlace privado. O todo, o nada. Dos
llamadas a externos quedan **fuera** de ese límite a propósito:

- **El cobro (E3)** ocurre *antes* de abrir la transacción, en `VentaServiceImpl`, que por eso
  no lleva `@Transactional` de clase. Una llamada HTTP lenta dentro de la transacción mantendría
  bloqueadas las filas de `eventos.tipo_entrada` mientras la pasarela responde. Además, un cobro
  no se deshace con un `ROLLBACK`. Si la transacción falla después de cobrar, se **compensa**
  explícitamente con `PasarelaDePago.revertir`.
- **La factura (E4 + E5)** se **registra** en el outbox dentro de la transacción y **sale** al broker
  después, desde `DespachadorDeEventos` (ADR-011). Si la compra se revierte, el evento también; si
  el broker está caído, el mensaje espera en la base. Llamar a AFIP de forma síncrona dentro de la compra tendría los dos problemas
  del cobro: filas bloqueadas y un efecto no reversible, más la lentitud conocida de AFIP.

## 6. Qué pasa si un externo se cae

| Falla | Qué ve el usuario | Qué pasa con los datos |
|---|---|---|
| **Pasarela lenta o caída** | **503** con `Retry-After` a los 5 s como máximo (o en el acto con el circuito abierto), distinto del **402** de un rechazo de negocio | No se abre la transacción: ni cupo descontado ni orden. El **carrito queda intacto** para reintentar. En la compra como invitado, un estado ambiguo bloquea un nuevo cobro con la misma `Idempotency-Key` hasta conciliar. |
| **La compra falla después de cobrar** (por ejemplo, falta de cupo) | Error de la compra | Rollback completo y **compensación** del cobro (`revertir`). Si la reversión también fallara, el cobro queda huérfano con un log `ERROR`. Es una deuda declarada en CLAUDE.md §10. |
| **Facturación o AFIP caídos** | Nada: **la venta ya está confirmada** | El mensaje espera en la cola durable `orden.pagada`. Al volver, se consume. Si el consumo falla, Artemis reintenta (3 entregas con 5 s de demora) y después lo manda a la **DLQ**. La inserción es idempotente (restricción única + `ON CONFLICT`), así que un reintento no duplica facturas. |
| **Broker caído** | Nada: la venta ya está confirmada | Los eventos quedan en `mensajeria.outbox` y el despachador los reintenta con espera creciente hasta que el broker vuelve. **No se pierden mensajes** (`MensajeriaOutboxIntegrationTest`). Un corte entre el envío y la marca de publicado puede repetir un mensaje: cada consumidor deduplica. |
| **AFIP lento o con Fault técnico** | Nada | Timeout de 5 s y circuit breaker; la factura se revierte, el mensaje vuelve a la cola y, tras 3 entregas, va a la `DLQ`. Un Fault de negocio (CUIT inválido) deja la factura `RECHAZADA` sin reintentar. |
| **Gateway de IA o proveedor caídos** | "No pudimos sugerir una descripción", en menos de 6 s | Nada se guarda: el evento se carga igual a mano. |
| **SMTP caído** | Nada: la compra o la invitación se confirman igual | El correo queda en `notificaciones.correo` y el worker lo reintenta con espera creciente (hasta 1 h). Si el proceso cae justo después de enviar, el mail puede llegar dos veces. |

## 7. Detalle de la mensajería

- **Mensajes:** `TextMessage` persistentes con JSON, sin nombres de clases Java en los headers.
  `orden.pagada` lleva `{idOrden, idComprador, total, cobradaEn, compradorNombre,
  compradorEmail}`; `ticket.emitido` lleva la orden, el comprador y la **huella** (SHA-256) de cada
  QR, nunca el QR que habilita el ingreso.
- **Publicación:** outbox → `DespachadorDeEventos` cada 2 s, en una sesión JMS transaccional.
- **Consumo:** sesiones JMS transaccionales; el ACK llega después del commit en la base. Facturación,
  Accesos y Notificaciones deduplican con restricciones únicas (`ON CONFLICT`).
- **Garantía:** entrega *al menos una vez* con efecto idempotente.
- **Configuración:** `infra/artemis/broker.xml` (direcciones durables, 3 entregas con 5 s de demora
  y `DLQ`). Guion de la demo (broker apagado, duplicado, DLQ): [mensajeria.md](mensajeria.md).

> El plan completo con fechas y responsables está en [plan-entregas.md](plan-entregas.md).

Al cambiar una integración, actualizar **la tabla, el `.mmd` y sus exports PNG/SVG** en el mismo
commit. El PDF de `entrega-c2/` es la foto del 19/10 y no se regenera.
