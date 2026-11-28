# Mensajería de Passly

Levantar el entorno de demo siguiendo el README. En la [consola de Artemis](http://localhost:8161/console)
usar las credenciales del `.env`. El broker usa un volumen persistente y carga
`infra/artemis/broker.xml`.

- La cola `orden.pagada` entrega cada orden a Facturación, que consulta el mock SOAP. Una factura
  aprobada queda `AUTORIZADA` con CAE. En modo `negocio`, queda `RECHAZADA` con el motivo fiscal.
- El tópico `ticket.emitido` tiene dos colas durables. Accesos precarga huellas de los QR para
  identificar entradas de otro evento. Tickets sigue haciendo la validación y el consumo de
  uso único. Notificaciones prepara un correo con los QR adjuntos por cada compra con cuenta.
  La compra invitada conserva la recuperación por enlace privado.
- El outbox guarda ambos eventos en la misma transacción que la compra. Su publicador confirma
  la entrega en Artemis antes de marcar el registro como publicado. Un corte entre ambos pasos
  puede causar una entrega repetida. Facturación, Accesos y Notificaciones la deduplican en la base.

## Demostrar recuperación y DLQ

1. Con el sistema levantado, ejecutar `docker compose stop artemis`. Comprar con un usuario
   registrado y verificar que el QR se muestra aunque el broker esté apagado.
2. Consultar `SELECT destino, id_orden, intentos FROM mensajeria.outbox WHERE publicado_en IS NULL;`.
   Ejecutar `docker compose start artemis`. Los dos eventos se publican al recuperar la conexión.
3. Consultar `facturacion.factura` para ver el CAE y abrir [Mailpit](http://localhost:8025) para
   ver las entradas adjuntas. En Artemis, el tópico debe listar `accesos.ticket.emitido` y
   `notificaciones.ticket.emitido`. Al reenviar la emisión válida, debe conservarse una sola
   preparación de correo por orden.
4. Cambiar a `AFIP_MOCK_MODO=tecnico`, recrear solo el mock con `docker compose up -d afip-mock` y
   realizar otra compra. Tras tres entregas totales, el mensaje debe quedar en `DLQ`. Volver a
   `normal` y mover el mensaje desde la DLQ a la cola original para verificar el reproceso.
   Para un fallo de un suscriptor del tópico, reprocesar hacia la cola del suscriptor afectado.

Si falla SMTP, la cola de correos registra el intento y el despachador vuelve a intentar sin tocar la
compra. La deduplicación de órdenes se aplica al procesamiento JMS. SMTP no permite confirmar de
forma atómica el envío y su registro local.
