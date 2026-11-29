# Registro de defectos

Cada defecto que encuentra el equipo se registra acá apenas se detecta, aunque se corrija en el
momento. Un defecto registrado y corregido por el equipo vale más que uno que encuentra la
cátedra.

**Severidad:** crítica (se pierde plata, datos o se rompe una regla de seguridad), alta (un
recorrido de la visión no funciona), media (funciona con un rodeo), baja (cosmético).

| Id | Descripción | Severidad | Cómo se detectó | Estado | Corrección |
|---|---|---|---|---|---|
| DEF-001 | Ventas permitía comprar entradas de un evento en **borrador** o **cancelado**. Adivinando el id de un tipo de entrada se podía agregar al carrito (con cuenta o como invitado, en el cancelado) y, con cuenta, confirmar cobraba la tarjeta antes de que Eventos rechazara el descuento de cupo, para revertir el cobro después. | Crítica: es un IDOR/BFLA sobre una fiesta no anunciada y un cobro que no debía ocurrir | Revisión de código durante PAS-25 (link compartible); quedó anotado en CLAUDE.md §9 como hallazgo fuera de alcance y se cargó como PAS-37 | Corregido | PAS-37: Ventas rechaza con **409** al agregar al carrito (con cuenta y como invitado) y **antes de cobrar** al confirmar. Eventos ya informaba `hayDisponibilidad=false` fuera de `PUBLICADO` desde PAS-35, y `descontarCupo` sigue siendo la última barrera dentro de la transacción. Tests: `ConfirmarCompraTest` (borrador, cancelado, cancelado con carrito abierto sin cobro) y `AltasInvitadosIntegrationTest.invitadoNoAgregaEntradasDeEventosFueraDeVenta`. Demo: `docs/http/14-compra-fuera-de-venta.http`. |
| DEF-002 | Test inestable: `TicketServiceTest` y `GeneradorDeQrTest` fallaban a veces con `com.google.zxing.NotFoundException`. El test genera el QR y lo vuelve a leer con el detector genérico de ZXing, que no encuentra el patrón en ~0,6 % de los QR sintéticos perfectos (medido: 12 de 2000, con cualquier nivel de corrección y tamaño). Con 3 QR por corrida, fallaba en ~3 % de las corridas. | Menor: no afecta al producto (con una cámara real la imagen nunca es tan "pura"), pero rompe la condición de 0 tests inestables | CI de `develop` del 28/11, primera corrida después de PAS-57. Antes había pasado 3 veces seguidas | Corregido | Los tests leen el QR con `DecodeHintType.PURE_BARCODE`, el modo para imágenes generadas y alineadas: 0 fallas en 2000. Lección: un test que usa datos aleatorios necesita una prueba de estrés para saber si es determinista. |
| DEF-003 | El índice único de email sin distinguir mayúsculas (`lower(email)`) **nunca se creaba en una base nueva**. La migración del 18/10 corría antes de que Hibernate creara `usuarios.usuario`, y el `IF to_regclass(...)` lo salteaba. En una base recién creada se podían registrar `Ana@x.com` y `ana@x.com` como cuentas distintas si se esquivaba el chequeo del servicio. | Mayor: la regla la cubría el servicio (`existsByEmailIgnoreCase`), pero no había garantía en la base ante dos altas concurrentes | Al pasar a Flyway (PAS-48): el `pg_dump` de una base nueva no tenía el índice | Corregido | `V1__esquema_inicial.sql` crea el índice en toda base. |
| DEF-004 | Hueco en los tests del patrón State: `MatrizDeEstadosDeEventoTest` verificaba que cada operación se **permitiera** en cada estado, pero no que **hiciera efecto**. Si se borraba `evento.aplicarDatos(...)` en `Borrador.editarDatos`, la suite seguía en verde. | Mayor (de calidad de tests): un cambio que rompe la edición de eventos no lo detectaba ningún test unitario | Mutation testing con PIT (PAS-49): 9 mutantes vivos en `Borrador` y `Publicado` | Corregido | `EfectosDeLasOperacionesDeEventoTest` verifica el efecto de cada operación permitida y los bordes de cupo. PIT pasó de 36 % a 63 %, con umbral de 60 % en CI. |
| DEF-005 | Dependencias con vulnerabilidades conocidas en el jar: Tomcat 11.0.24 (4 CVE **críticas**, entre ellas un bypass de restricciones de seguridad) y Jackson 3.1.5 (5 **altas**, denegación de servicio). | Crítica: falla de seguridad explotable en el servidor web | Trivy sobre el jar compilado (PAS-49) | Corregido | Spring Boot 4.1.1 → 4.1.3 (Tomcat 11.0.27 y Jackson 3.1.8): 0 CVE altas o críticas. Trivy queda en el CI y falla el build ante una nueva. |
| DEF-006 | Quien está sin sesión en un evento, toca **Ingresar** en el encabezado y crea una cuenta (o ingresa) termina en la cartelera (`/`) y no en ese evento. El botón no manda de dónde viene. El otro camino, "Ingresar y continuar con mi cuenta" desde el carrito de invitado, sí vuelve con la selección. | Menor: funciona con un rodeo (volver a abrir el link, o entrar desde el carrito de invitado) | Ejecución del caso CP-05-01 (PAS-55), 29/11 | **Abierto** | Pendiente: pasar `state.from` en el enlace "Ingresar" de `frontend/src/layout/Header.tsx`, como hace `RutaPrivada`. |
| DEF-007 | Test inestable: `PruebasDeSeguridadTest.losLogsNoTienenContraseniasTokensNiTarjetas` comprueba que el log no contenga `987` (el código de seguridad de la tarjeta de prueba), y esos tres dígitos pueden aparecer en cualquier hora o id. Falló porque una línea decía `21:02:51.987Z`. **No es una filtración.** | Menor: rompe la condición de 0 tests inestables | CI del PR #55, intento 1 del run 46309668067 (PAS-55) | **Abierto** | Pendiente: usar un valor que no pueda salir por azar o buscar el código como campo (`codigoSeguridad`). El reintento pasó. |
| DEF-008 | Test inestable: `MensajeriaIntegrationTest.compraConfirmadaEsperaEnElBrokerHastaReactivarConsumidor` agotó su espera de 10 s sin ver la factura `AUTORIZADA`. | Menor: rompe la condición de 0 tests inestables | CI del PR #55, intento 1 del run 46309668067 (PAS-55) | **Abierto**, causa sin confirmar | Pendiente de análisis. El reintento sobre el mismo commit pasó. |

## DEF-001: decisiones

- **409 y no 404 en el flujo con cuenta.** El tipo de entrada existe y su disponibilidad ya es
  pública (`GET /api/tipos-entrada/{id}/disponibilidad`); lo que se rechaza es la operación en el
  estado actual. Para no filtrar información, el mensaje es genérico ("no está disponible para la
  venta") y no distingue borrador, cancelado ni agotado.
- **El invitado conserva el 404 para el borrador.** El flujo invitado ya consultaba
  `consultarEventoPublico`, que oculta los borradores (PAS-25); se mantuvo. Para el cancelado, que
  `consultarEventoPublico` deja pasar a propósito, ahora responde 409.
- **Validar antes de cobrar, y no solo en la transacción.** El chequeo nuevo en
  `VentaServiceImpl.confirmarCompra` evita cobrar y revertir. Si el evento se cancela justo entre
  el chequeo y el commit, `descontarCupo` lo rechaza dentro de la transacción y el cobro se
  revierte como cualquier otra falla de confirmación.
- **Sin joins ni dependencias nuevas.** Ventas no conoce el estado del evento: usa
  `hayDisponibilidad`, que Eventos calcula con `admiteVentas()` del patrón State.
