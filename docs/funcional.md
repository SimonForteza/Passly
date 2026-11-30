# Passly — Documentación funcional (historias de usuario)

> Entregable del Checkpoint 2 (PAS-28). Este documento describe **qué hace Passly**, no cómo
> está construido: la arquitectura está en `CLAUDE.md` y las integraciones en
> [integraciones.md](integraciones.md). La fuente es la *visión de producto* de CLAUDE.md §1
> (cinco recorridos acordados el 18/10). Historias, criterios y estado actualizados el
> **29/11/2026** (PAS-55) sobre `develop`, contrastados con el código y los tests.
>
> **Prototipo navegable (Figma):** [recorrido del comprador](https://www.figma.com/proto/aQFl7PEjpuIVy9DjmbPJ3W/Passly?node-id=4-3&starting-point-node-id=4%3A3)
> · [archivo de diseño](https://www.figma.com/design/aQFl7PEjpuIVy9DjmbPJ3W/Passly). Flujos de inicio: *Comprador — compra
> con tarjeta*, *Organizador — panel y eventos*, *Comprador — mobile* (página "Web — Passly") y *Validador — escaneo y
> resultados* (página "App - Passly"). El prototipo es de diseño: algunas pantallas del panel (ventas, reportes,
> configuración) muestran funciones que todavía no existen en la app; el estado real es el de la tabla de abajo.

**Estado:** ✅ implementada en `main` · 🟡 parcial · ⏳ planificada (sin código).

## 1. Actores

| Actor | Quién es | Cómo obtiene el acceso |
|---|---|---|
| **Comprador sin cuenta** | Alguien que llega a la cartelera o a un link y quiere comprar sin registrarse | Ninguno: navega y compra como invitado |
| **Comprador registrado** | Tiene cuenta; ve sus compras en un solo lugar | Registro público (siempre crea una cuenta de comprador) |
| **Organizador** (dueño o staff) | Trabaja para una productora: crea y publica sus eventos | Crea su productora (queda como dueño) o acepta una invitación como staff |
| **Validador** | Controla el ingreso en la puerta de los eventos de una productora | Invitación del dueño de la productora |
| **Admin** | Administra la plataforma | Cuenta de administrador |

Una persona puede tener varios roles a la vez. Un organizador también compra entradas, y alguien
puede ser staff en una productora y validador en otra. Lo que puede hacer **sobre las fiestas de
una productora** depende de su tarea en esa productora, no de su tipo de cuenta.

![Casos de uso](diagramas/casos-de-uso.png)

Fuente editable: [`diagramas/casos-de-uso.mmd`](diagramas/casos-de-uso.mmd).

## 2. Mapa: historias, prioridad y recorridos

| Historia | MoSCoW | Por qué esa prioridad | Estado | Criterios |
|---|---|---|---|---|
| HU-01 · Navegar la cartelera y la página de una productora | **Must** | Sin cartelera no existe el recorrido de quien entra sin link. | ✅ | 4 |
| HU-02 · Llegar por el link de un evento | **Must** | Es el recorrido principal de difusión de una productora. | ✅ | 4 |
| HU-03 · Comprar con tarjeta y recibir los QR | **Must** | Es la fuente de ingresos (BR-02). | ✅ | 10 |
| HU-04 · Comprar como invitado y recuperar la orden | **Should** | Reduce la fricción de compra; el recorrido con cuenta ya cubre el cobro. | ✅ | 7 |
| HU-05 · Registrarse o ingresar sin perder lo que estaba haciendo | **Must** | Sin cuenta ni retorno, quien llega por link abandona la compra. | ✅ | 6 |
| HU-06 · Ver mis entradas y descargar los QR | **Must** | Sin el QR el comprador no puede ingresar. | ✅ | 5 |
| HU-07 · Crear mi productora | **Must** | Sin productora no se publica ningún evento. | ✅ | 5 |
| HU-08 · Crear, editar y publicar un evento | **Must** | Protege las condiciones de venta (BR-01). | ✅ | 9 |
| HU-09 · Compartir el link de mi evento | **Could** | El link se puede copiar de la barra del navegador. | ✅ | 3 |
| HU-10 · Sumar staff y validadores a mi productora | **Should** | Una productora de una persona puede operar sin invitar. | ✅ | 6 |
| HU-11 · Validar entradas en la puerta | **Must** | Es el control que impide el doble ingreso. | ✅ | 8 |
| HU-12 · Dar de alta cuentas con permisos especiales | **Should** | Se usa para administrar la plataforma, no para vender. | ✅ | 4 |
| HU-13 · Recibir mis entradas por mail con una cuenta | **Should** | Las entradas ya están disponibles en "Mis entradas". | ✅ | 5 |
| HU-14 · Cancelar un evento y avisar a los compradores | **Should** | La cancelación es excepcional; el reintegro queda fuera. | ✅ | 6 |
| HU-15 · Facturar cada orden pagada sin frenar la venta | **Should** | Obligación fiscal que puede regularizarse después: no bloquea la venta (BR-03). | ✅ | 8 |
| HU-16 · Sugerir la descripción de un evento con IA | **Should** | Lo pide la consigna (eje E), pero el evento se puede cargar sin el asistente. | ✅ | 8 |

**Won't (esta versión):** reintegros al cancelar un evento y reventa de entradas entre compradores.

| Recorrido de la visión | Historias |
|---|---|
| 1. La productora crea, publica y comparte el link | HU-07, HU-08, HU-09, HU-10, HU-14, HU-16 |
| 2. Comprador que llega por el link | HU-02, HU-05 |
| 3. Comprador que entra sin link (cartelera) | HU-01 |
| 4. Compra con pasarela integrada y QR | HU-03, HU-04, HU-06, HU-13, HU-15 |
| 5. Validación en el ingreso | HU-11 |
| Administración | HU-12 |

## 3. Historias de usuario

Cada criterio tiene un id (`HU-XX.Cn`). Su caso de prueba, el test que lo ejecuta y el resultado están en
[entrega-final/testing.md](entrega-final/testing.md), partes 2 y 3.

### HU-01 · Navegar la cartelera y la página de una productora — ✅ (PAS-17, PAS-26, PAS-47)

**MoSCoW: Must.** **Como** comprador (con o sin cuenta) **quiero** ver los eventos de todas las productoras, buscarlos y filtrarlos **para** elegir a cuál ir.

- **HU-01.C1 · Cartelera pública sin borradores** (positivo). **Dado** un evento publicado y un borrador, **cuando** pido `GET /api/eventos` sin sesión, **entonces** la respuesta es 200, la lista incluye el publicado y no incluye el borrador.
- **HU-01.C2 · Filtrar por productora** (positivo). **Dado** dos productoras con eventos publicados, **cuando** pido `GET /api/eventos?productora={id}`, **entonces** la lista tiene solo los eventos publicados de esa productora.
- **HU-01.C3 · Productora sin eventos publicados** (borde). **Dado** una productora sin eventos publicados, **cuando** filtro la cartelera por ella, **entonces** la respuesta es 200 con una lista de 0 elementos.
- **HU-01.C4 · Buscar sin distinguir mayúsculas ni tildes** (borde). **Dado** la cartelera con el evento "Festival de Jazz - Verano", **cuando** escribo `JÁZZ` en "Buscar evento" y después `zzzz`, **entonces** con `JÁZZ` se ve la tarjeta de ese evento; con `zzzz` se ven 0 tarjetas y el texto "Ningún evento coincide con “zzzz”".

### HU-02 · Llegar por el link de un evento — ✅ (PAS-25)

**MoSCoW: Must.** **Como** comprador **quiero** abrir el link que compartió la productora **para** ver el evento y comprar sin buscarlo.

- **HU-02.C1 · Link de un evento publicado** (positivo). **Dado** el link de un evento publicado, **cuando** lo abro sin sesión, **entonces** la respuesta es 200 con sus tipos de entrada, precios y cupos, y la pantalla permite elegir cantidades.
- **HU-02.C2 · Borrador ajeno o id inexistente** (negativo). **Dado** el link de un borrador o un id que no existe, **cuando** lo abre alguien que no gestiona esa productora, **entonces** la respuesta es 404 en los dos casos y no se muestra ningún dato del evento.
- **HU-02.C3 · Vista previa del propio borrador** (positivo). **Dado** un borrador de mi productora, **cuando** lo abro con mi sesión, **entonces** la respuesta es 200 con estado `BORRADOR`.
- **HU-02.C4 · Link de un evento cancelado** (borde). **Dado** un evento cancelado, **cuando** abro su link sin sesión, **entonces** la respuesta es 200 con estado `CANCELADO`, la pantalla dice "Este evento fue cancelado." y no hay botón de compra.

### HU-03 · Comprar con tarjeta y recibir los QR — ✅ (PAS-8, PAS-20, PAS-29, PAS-30, PAS-37, PAS-52, PAS-62)

**MoSCoW: Must.** **Como** comprador registrado **quiero** pagar con tarjeta **para** recibir una entrada con QR por cada lugar.

- **HU-03.C1 · Pago aprobado** (positivo). **Dado** un carrito con N entradas de un evento publicado, **cuando** pago con una tarjeta aprobada, **entonces** la respuesta es 201, se crea 1 orden, se emiten N tickets con QR y el cupo baja en N.
- **HU-03.C2 · Pago rechazado** (negativo). **Dado** un carrito con entradas, **cuando** pago con una tarjeta rechazada, **entonces** la respuesta es 402, se crean 0 órdenes, el cupo no cambia y el carrito conserva sus líneas.
- **HU-03.C3 · Falla después de cobrar** (negativo). **Dado** un carrito donde una línea supera el cupo disponible, **cuando** pago con una tarjeta aprobada, **entonces** la respuesta es 409, el cobro se revierte, se crean 0 órdenes y el cupo de todas las líneas queda como estaba.
- **HU-03.C4 · Pasarela caída o lenta** (negativo). **Dado** la pasarela devuelve error o tarda más de 5 s, **cuando** pago, **entonces** la respuesta es 503 con `Retry-After`, llega en 5 s como máximo desde el envío del cobro, se crean 0 órdenes y el carrito sigue intacto.
- **HU-03.C5 · Carrito vencido** (borde). **Dado** pasaron más de 5 minutos desde que se creó el carrito, **cuando** intento pagar, **entonces** la pantalla muestra "Tu carrito venció" con "Volver a elegir entradas", el pago se rechaza (409, o 422 si el contenedor ya cerró la sesión por 5 minutos sin uso) y no se hace ningún cobro.
- **HU-03.C6 · Reintento con la misma Idempotency-Key** (borde). **Dado** una compra ya confirmada, **cuando** repito el mismo pedido con la misma clave, **entonces** recibo el mismo 201 con la misma orden y hay 1 solo cobro; con la misma clave y otra tarjeta recibo 409.
- **HU-03.C7 · Pedido sin Idempotency-Key válida** (negativo). **Dado** un comprador con sesión, **cuando** confirmo sin la clave o con una que no es UUID, **entonces** la respuesta es 400 y la pasarela no recibe ningún cobro.
- **HU-03.C8 · Entrada que no está a la venta** (negativo). **Dado** una entrada de un borrador o de un evento cancelado, **cuando** la agrego al carrito o confirmo un carrito que ya la tenía, **entonces** la respuesta es 409 y la pasarela no recibe ningún cobro.
- **HU-03.C9 · No se guardan datos de tarjeta** (borde). **Dado** una compra con tarjeta, **cuando** reviso lo que se persiste y los logs, **entonces** el número de tarjeta y el código de seguridad aparecen 0 veces.
- **HU-03.C10 · Recarga en medio de la compra** (borde). **Dado** un carrito con 1 línea, **cuando** el navegador vuelve a pedir el carrito con la cookie de sesión anterior (lo que pasa al recargar con un pedido en vuelo), **entonces** la respuesta es 200, el carrito conserva su línea y el id de sesión no cambia. (DEF-013)

### HU-04 · Comprar como invitado y recuperar la orden — ✅ (PAS-42)

**MoSCoW: Should.** **Como** comprador sin cuenta **quiero** comprar dejando mi nombre y mi email **para** no tener que registrarme.

- **HU-04.C1 · Compra sin cuenta** (positivo). **Dado** una selección sin sesión, **cuando** completo nombre, email y tarjeta aprobada, **entonces** la respuesta es 200 con 1 orden sin comprador asociado y 1 ticket por unidad, no se crea ninguna cuenta y se encola 1 mail con el enlace privado.
- **HU-04.C2 · Recuperar el enlace** (positivo). **Dado** una orden de invitado, **cuando** pido un enlace nuevo con el número de orden y el email, **entonces** la respuesta es 202 coincidan o no los datos, el enlace anterior da 404 y se envían como máximo 3 enlaces nuevos por hora por orden y email.
- **HU-04.C3 · Tarjeta rechazada o cupo agotado** (negativo). **Dado** una selección de invitado, **cuando** pago con tarjeta rechazada, o el cupo llegó a 0, **entonces** la respuesta es 402 o 409 respectivamente y no se crea la orden.
- **HU-04.C4 · Resultado de pago desconocido** (negativo). **Dado** la pasarela no responde o falla la reversión, **cuando** confirmo y repito con la misma clave, **entonces** la primera respuesta es 503, la segunda 409, hay 1 solo pedido de cobro y 0 órdenes.
- **HU-04.C5 · Enlace vencido o adulterado** (borde). **Dado** un enlace con un carácter de más o con la fecha de vencimiento pasada (30 días después del último evento), **cuando** consulto la orden, **entonces** la respuesta es 404.
- **HU-04.C6 · Correo caído** (negativo). **Dado** el servidor SMTP no responde, **cuando** se envía el mail de la orden, **entonces** el correo queda en estado `REINTENTO` con un próximo intento futuro y se envía cuando el servidor vuelve.
- **HU-04.C7 · Pedido desde otro origen** (negativo). **Dado** una página de otro sitio, **cuando** intenta operar el carrito de invitado, **entonces** la respuesta es 403.

### HU-05 · Registrarse o ingresar sin perder lo que estaba haciendo — ✅ (PAS-5, PAS-15, PAS-25, PAS-33, PAS-34)

**MoSCoW: Must.** **Como** comprador que llegó por un link **quiero** crear una cuenta o ingresar en medio de la compra **para** seguir donde estaba.

- **HU-05.C1 · Registro que vuelve al evento** (positivo). **Dado** abrí un evento y fui a ingresar, **cuando** elijo crear una cuenta y completo el alta, **entonces** quedo con la sesión iniciada en la URL de ese mismo evento.
- **HU-05.C2 · La selección de invitado se conserva** (positivo). **Dado** elegí entradas como invitado, **cuando** ingreso y continúo con mi cuenta, **entonces** el carrito de la cuenta tiene las mismas cantidades y el de invitado queda con 0 líneas; sin sesión la transferencia da 401.
- **HU-05.C3 · Email ya registrado** (negativo). **Dado** un email que ya tiene cuenta, **cuando** intento registrarlo de nuevo, aun con otras mayúsculas, **entonces** la respuesta es 409 y no se crea otra cuenta.
- **HU-05.C4 · El registro público no da permisos** (negativo). **Dado** un alta sin sesión, **cuando** pido el rol `ADMIN`, **entonces** la respuesta es 401 y la cuenta no se crea.
- **HU-05.C5 · Credenciales incorrectas** (negativo). **Dado** una clave incorrecta o un email que no existe, **cuando** intento ingresar, **entonces** la respuesta es 401 con el mismo mensaje en los dos casos y el navegador no guarda sesión.
- **HU-05.C6 · Contraseña demasiado corta** (borde). **Dado** un alta con una contraseña de 7 caracteres, **cuando** envío el formulario, **entonces** la respuesta es 400 con un error en el campo `password`.

### HU-06 · Ver mis entradas y descargar los QR — ✅ (PAS-18, PAS-20)

**MoSCoW: Must.** **Como** comprador registrado **quiero** ver mis compras **para** tener mis entradas a mano el día del evento.

- **HU-06.C1 · Entradas de una orden** (positivo). **Dado** una orden pagada, **cuando** la consulto con mi sesión, **entonces** veo 1 QR por entrada, con su categoría.
- **HU-06.C2 · Próximas y pasadas** (borde). **Dado** órdenes de eventos futuros, **cuando** abro "Mis entradas" y cambio de pestaña, **entonces** las órdenes de eventos futuros están en "Próximas" y no en "Pasadas".
- **HU-06.C3 · Orden de otra persona** (negativo). **Dado** una orden de otro comprador, **cuando** intento verla, **entonces** la respuesta es 404 para la orden y no recibo sus tickets ni su historial.
- **HU-06.C4 · Sin sesión** (negativo). **Dado** una orden existente, **cuando** la pido sin token, **entonces** la respuesta es 401.
- **HU-06.C5 · Descargar el QR** (positivo). **Dado** una orden con entradas, **cuando** toco descargar en una entrada, **entonces** el navegador baja un archivo PNG.

### HU-07 · Crear mi productora — ✅ (PAS-13, PAS-16, PAS-43)

**MoSCoW: Must.** **Como** persona que organiza fiestas **quiero** crear mi productora **para** publicar eventos con su nombre.

- **HU-07.C1 · Alta de productora** (positivo). **Dado** una cuenta con sesión, **cuando** completo el nombre comercial, **entonces** la productora se crea, quedo como `DUENIO` y mi cuenta pasa a tener rol `ORGANIZADOR`.
- **HU-07.C2 · Nombre repetido** (negativo). **Dado** un nombre comercial en uso, **cuando** intento crear otra con ese nombre, **entonces** la respuesta es 409 y mi rol no cambia.
- **HU-07.C3 · Nombre vacío** (negativo). **Dado** una cuenta con sesión, **cuando** envío el nombre vacío, **entonces** la respuesta es 400 y mi rol no cambia.
- **HU-07.C4 · Logo con un esquema peligroso** (negativo). **Dado** una cuenta con sesión, **cuando** cargo como logo una URL `javascript:`, **entonces** la respuesta es 400.
- **HU-07.C5 · CUIT repetido** (negativo). **Dado** una productora con el CUIT 20123456786, **cuando** doy de alta otra con el mismo CUIT, **entonces** la respuesta es 409 en ProblemDetail y se crea 0 productoras. (DEF-016)

### HU-08 · Crear, editar y publicar un evento — ✅ (PAS-12, PAS-17, PAS-19, PAS-35, PAS-47, PAS-52)

**MoSCoW: Must.** **Como** organizador **quiero** cargar un evento con sus entradas, revisarlo y publicarlo **para** ponerlo a la venta sin alterar lo ya vendido.

- **HU-08.C1 · Publicar un borrador con cupo** (positivo). **Dado** un borrador con fecha futura y al menos 1 entrada con cupo, **cuando** lo publico, **entonces** la respuesta es 200, el estado es `PUBLICADO` y aparece en la cartelera.
- **HU-08.C2 · Republicar** (negativo). **Dado** un evento publicado o cancelado, **cuando** pido publicarlo, **entonces** la respuesta es 409 y el estado no cambia.
- **HU-08.C3 · Publicado no cambia datos** (negativo). **Dado** un evento publicado, **cuando** cambio sus datos o una categoría existente, **entonces** la respuesta es 409 y no cambia ningún valor.
- **HU-08.C4 · Publicado amplía la oferta** (positivo). **Dado** un evento publicado con ventas, **cuando** sumo cupo o agrego una categoría, **entonces** el cupo total y el disponible suben en la cantidad pedida, y la categoría nueva aparece en el evento.
- **HU-08.C5 · Alta y edición de un borrador** (positivo). **Dado** un organizador dueño, **cuando** guarda un evento y después lo edita, **entonces** nace en `BORRADOR` y se pueden cambiar nombre, descripción, fecha y lugar.
- **HU-08.C6 · Evento de otra productora** (negativo). **Dado** un organizador de otra productora o sin membresía, **cuando** intenta gestionar mi evento, **entonces** la respuesta es 403 y el evento no cambia.
- **HU-08.C7 · Publicar sin cupo o con fecha pasada** (borde). **Dado** un borrador con fecha pasada o sin cupo, **cuando** lo publico, **entonces** la respuesta es 409 y sigue en `BORRADOR`.
- **HU-08.C8 · Edición concurrente** (borde). **Dado** dos personas abrieron el mismo borrador, **cuando** la segunda guarda con la revisión vieja (`If-Match`), **entonces** la respuesta es 412 y el cambio de la primera se conserva.
- **HU-08.C9 · Portada que no es una imagen** (negativo). **Dado** un evento en borrador o publicado, **cuando** subo un archivo que no es JPG, PNG ni WebP, o de más de 2 MB, **entonces** el archivo se rechaza (400 si no es imagen) y no se guarda.

### HU-09 · Compartir el link de mi evento — ✅ (PAS-25)

**MoSCoW: Could.** **Como** organizador **quiero** copiar el link público de un evento **para** difundirlo en redes o por WhatsApp.

- **HU-09.C1 · Copiar el enlace** (positivo). **Dado** un evento publicado de mi productora, **cuando** toco "Copiar enlace público", **entonces** el portapapeles contiene `{origen}/eventos/{id}` y se muestra "Enlace público copiado".
- **HU-09.C2 · El enlace copiado abre el evento** (positivo). **Dado** el enlace copiado, **cuando** lo abre alguien sin sesión, **entonces** la respuesta es 200 con el evento.
- **HU-09.C3 · Borrador sin enlace público** (negativo). **Dado** un evento en borrador, **cuando** abro su gestión y pruebo su URL sin sesión, **entonces** no hay botón "Copiar enlace público" y la URL responde 404.

### HU-10 · Sumar staff y validadores a mi productora — ✅ (PAS-16, PAS-43)

**MoSCoW: Should.** **Como** dueño de una productora **quiero** invitar por email a staff o validadores **para** repartir el trabajo sin compartir mi cuenta.

- **HU-10.C1 · Invitar y aceptar** (positivo). **Dado** soy dueño, **cuando** invito un email como `STAFF` y esa persona acepta con su cuenta, **entonces** se encola 1 mail con un enlace de 7 días, la persona figura como integrante una sola vez y aceptar de nuevo devuelve 200 sin duplicarla.
- **HU-10.C2 · Reenviar o revocar** (borde). **Dado** una invitación pendiente, **cuando** la reenvío o la revoco, **entonces** el enlace anterior deja de servir: 404 tras el reenvío y 410 tras la revocación.
- **HU-10.C3 · Otra cuenta o enlace vencido** (negativo). **Dado** una invitación, **cuando** la acepta otro email, o pasaron los 7 días, **entonces** la respuesta es 403 o 410 respectivamente y no se agrega ningún integrante.
- **HU-10.C4 · Quién puede invitar y qué** (negativo). **Dado** alguien que no es dueño, o un dueño, **cuando** invita sin ser dueño, invita como `DUENIO` o repite una pendiente, **entonces** la respuesta es 403, 400 o 409 respectivamente.
- **HU-10.C5 · Aceptación simultánea** (borde). **Dado** una invitación pendiente, **cuando** se acepta dos veces a la vez, **entonces** las dos respuestas son 200 y hay 1 sola membresía.
- **HU-10.C6 · Correo caído** (negativo). **Dado** el servidor SMTP no responde, **cuando** se envía la invitación, **entonces** la invitación queda guardada y el correo se reintenta hasta entregarse.

### HU-11 · Validar entradas en la puerta — ✅ (PAS-20, PAS-31, PAS-51)

**MoSCoW: Must.** **Como** validador de una productora **quiero** escanear el QR de cada entrada **para** dejar pasar solo entradas válidas, una vez cada una.

- **HU-11.C1 · QR válido** (positivo). **Dado** un QR sin usar del evento elegido, **cuando** lo valido, **entonces** el resultado es `VALIDO` y la entrada queda usada con su hora.
- **HU-11.C2 · QR ya usado** (negativo). **Dado** un QR validado antes, **cuando** lo valido de nuevo, **entonces** el resultado es `YA_USADO` con la hora del primer ingreso y quedan 2 intentos auditados.
- **HU-11.C3 · QR de otro evento** (negativo). **Dado** un QR de otro evento, **cuando** lo valido, **entonces** el resultado es `OTRO_EVENTO`, no se muestran datos del ticket y el ticket sigue sin usar.
- **HU-11.C4 · QR adulterado o inventado** (negativo). **Dado** un contenido alterado, desconocido o vacío, **cuando** lo valido, **entonces** el resultado es `INVALIDO` y no se consume ninguna entrada.
- **HU-11.C5 · Dos validadores a la vez** (borde). **Dado** la misma entrada, **cuando** dos validadores la escanean al mismo tiempo, **entonces** exactamente 1 recibe `VALIDO` y el otro `YA_USADO`.
- **HU-11.C6 · Quién puede validar** (negativo). **Dado** nadie con sesión, un comprador o alguien de otra productora, **cuando** intenta validar, **entonces** la respuesta es 401 sin sesión y 403 en los otros casos, y la entrada sigue sin usar.
- **HU-11.C7 · Evento no publicado** (borde). **Dado** un evento en borrador o cancelado, **cuando** valido una entrada para ese evento, **entonces** el resultado es `INVALIDO`.
- **HU-11.C8 · Escaneo con la cámara** (positivo). **Dado** un celular con cámara y la página servida por HTTPS o en localhost, **cuando** enfoco el QR, **entonces** se muestra el resultado sin escribir el código.

La validación existe como pantalla web `/validar` y como app Android (`app-validador/`); las dos usan los mismos 4 endpoints.

### HU-12 · Dar de alta cuentas con permisos especiales — ✅ (PAS-6, PAS-15, PAS-53)

**MoSCoW: Should.** **Como** admin **quiero** crear cuentas de organizador, validador o admin **para** administrar la plataforma sin que nadie se autoasigne permisos.

- **HU-12.C1 · Alta por un admin** (positivo). **Dado** soy admin, **cuando** creo una cuenta `VALIDADOR`, **entonces** la respuesta es 201 con ese rol, sin el hash de la clave, y la cuenta figura en el listado.
- **HU-12.C2 · Email repetido** (negativo). **Dado** un email que ya tiene cuenta, **cuando** lo doy de alta otra vez con otras mayúsculas, **entonces** la respuesta es 409.
- **HU-12.C3 · Sin permisos de admin** (negativo). **Dado** un anónimo, un comprador o un organizador, **cuando** crea una cuenta privilegiada o lista usuarios, **entonces** la respuesta es 401 al anónimo que intenta crearla y 403 a los autenticados sin ese rol.
- **HU-12.C4 · Perfil de otra cuenta** (negativo). **Dado** un usuario autenticado que no es admin, **cuando** pide el perfil de otro, **entonces** la respuesta es 403.

### HU-13 · Recibir mis entradas por mail con una cuenta — ✅ (PAS-41, PAS-51)

**MoSCoW: Should.** **Como** comprador registrado **quiero** recibir un mail con mis entradas al comprar **para** no depender de entrar a la web.

- **HU-13.C1 · Mail con los QR** (positivo). **Dado** compro N entradas con mi cuenta, **cuando** se confirma la compra, **entonces** recibo 1 mail con N archivos PNG, iguales a los QR de la orden.
- **HU-13.C2 · Broker y correo caídos** (negativo). **Dado** el broker y el servidor SMTP no responden, **cuando** compro, **entonces** la compra se confirma igual y el mail se envía cuando los dos vuelven.
- **HU-13.C3 · Mensaje repetido** (borde). **Dado** el evento `ticket.emitido` llega dos veces, **cuando** lo procesa Notificaciones, **entonces** hay 1 solo correo para la orden.
- **HU-13.C4 · Falla al procesar** (negativo). **Dado** Notificaciones no puede procesar el mensaje, **cuando** agota los intentos, **entonces** el mensaje queda en la `DLQ` y se puede reprocesar.
- **HU-13.C5 · La compra como invitado no duplica el mail** (borde). **Dado** una compra como invitado, **cuando** se confirma, **entonces** llega 1 mail con el enlace privado y 0 mails de "Tus entradas de Passly" con adjuntos.

### HU-14 · Cancelar un evento y avisar a los compradores — ✅ (PAS-35, PAS-54)

**MoSCoW: Should.** **Como** organizador **quiero** cancelar un evento publicado **para** avisar a los compradores y dejar de venderlo.

- **HU-14.C1 · Cancelar con ventas** (positivo). **Dado** un evento publicado con ventas, **cuando** lo cancelo, **entonces** el estado es `CANCELADO` y se encola 1 mail por comprador con el nombre, el lugar y sus órdenes; quien tiene 2 órdenes recibe 1 solo mail.
- **HU-14.C2 · Cancelar sin ventas** (borde). **Dado** un evento sin ventas, **cuando** lo cancelo, **entonces** queda `CANCELADO` y se encolan 0 mails.
- **HU-14.C3 · Cancelar dos veces** (negativo). **Dado** un evento cancelado, **cuando** lo cancelo de nuevo, **entonces** la respuesta es 409 y no se encola ningún mail nuevo.
- **HU-14.C4 · Cancelar un evento ajeno** (negativo). **Dado** un organizador de otra productora, **cuando** intenta cancelarlo, **entonces** la respuesta es 403.
- **HU-14.C5 · No se vende ni se lista** (negativo). **Dado** un evento cancelado, **cuando** alguien consulta la cartelera o compra una entrada que ya estaba en su carrito, **entonces** no figura en la cartelera, no tiene disponibilidad y la compra da 409 sin cobrar.
- **HU-14.C6 · Correo caído** (negativo). **Dado** el servidor de correo no responde, **cuando** se envían los avisos, **entonces** la cancelación queda confirmada y cada correo se reintenta hasta entregarse.

**Fuera de alcance: los reintegros.** Passly no devuelve el dinero; el mail indica comunicarse con la productora.

### HU-15 · Facturar cada orden pagada sin frenar la venta — ✅ (PAS-32, PAS-50, PAS-51)

**MoSCoW: Should.** **Como** dueño de una productora **quiero** que cada compra confirmada genere su factura **para** cumplir con AFIP sin perder ventas si AFIP se cae.

- **HU-15.C1 · Factura autorizada** (positivo). **Dado** una compra confirmada, **cuando** el mensaje `orden.pagada` llega a Facturación, **entonces** hay 1 factura `AUTORIZADA` con el CAE que devolvió AFIP (mock SOAP).
- **HU-15.C2 · Mensaje duplicado** (borde). **Dado** una orden ya facturada, **cuando** llega otra vez su mensaje, **entonces** sigue habiendo 1 sola factura.
- **HU-15.C3 · Facturación detenida** (negativo). **Dado** el consumidor de `orden.pagada` está detenido, **cuando** alguien compra, **entonces** la compra responde 201, el mensaje queda en la cola y se factura cuando el consumidor vuelve.
- **HU-15.C4 · Compra revertida** (negativo). **Dado** una confirmación que falla antes del commit, **cuando** se hace rollback, **entonces** quedan 0 tickets y 0 mensajes para publicar.
- **HU-15.C5 · Rechazo fiscal** (negativo). **Dado** AFIP responde un Fault de negocio (CUIT inválido), **cuando** Facturación lo procesa, **entonces** la factura queda `RECHAZADA` sin CAE, con el motivo, y se consulta a AFIP 1 sola vez.
- **HU-15.C6 · AFIP con falla técnica** (negativo). **Dado** AFIP responde un Fault técnico, **cuando** Facturación reintenta, **entonces** hace 3 intentos, no deja factura y el mensaje termina en la `DLQ`.
- **HU-15.C7 · Respuesta con DTD (XXE)** (negativo). **Dado** AFIP responde un XML con DTD, **cuando** Facturación lo procesa, **entonces** la respuesta se rechaza, no se autoriza ninguna factura y el mensaje termina en la `DLQ`.
- **HU-15.C8 · El comprador ve el resultado** (negativo). **Dado** AFIP ya respondió por la factura de una orden, **cuando** el comprador abre el detalle de esa orden, **entonces** ve "Factura emitida" con el CAE, "AFIP rechazó la factura" con el motivo, o "en trámite" si todavía no hay respuesta; y quien pide la factura de una orden ajena recibe 404 (DEF-019).

### HU-16 · Sugerir la descripción de un evento con IA — ✅ (PAS-57)

**MoSCoW: Should.** **Como** organizador **quiero** que un asistente proponga la descripción de mi evento **para** publicarlo con un texto que yo revisé.

- **HU-16.C1 · Sugerencia que no se guarda sola** (positivo). **Dado** el formulario de un borrador con nombre y una IA disponible, **cuando** toco "Sugerir descripción con IA", **entonces** la propuesta se muestra aparte, tiene como máximo 800 caracteres y el campo no cambia hasta que elijo "Usar esta descripción".
- **HU-16.C2 · Asistente no disponible** (negativo). **Dado** sin API key o con el gateway caído, **cuando** pido una sugerencia, **entonces** la respuesta es 503 en menos de 6 s, se muestra "No pudimos sugerir una descripción" y el evento se puede guardar igual.
- **HU-16.C3 · Quién puede usarlo** (negativo). **Dado** un anónimo o un comprador, **cuando** pide una sugerencia, **entonces** la respuesta es 401 o 403 y el modelo no recibe el pedido.
- **HU-16.C4 · Sin nombre de evento** (negativo). **Dado** un organizador, **cuando** pide una sugerencia con el nombre en blanco, **entonces** la respuesta es 400 con un error en el campo `nombre`.
- **HU-16.C5 · Límite de uso** (borde). **Dado** un usuario hizo 10 pedidos en 1 minuto, **cuando** hace el pedido 11, **entonces** recibe 429 y otro usuario puede seguir pidiendo.
- **HU-16.C6 · Respuesta insegura del modelo** (negativo). **Dado** el modelo devuelve una URL, un email, su prompt, texto vacío o más de 800 caracteres, **cuando** se valida la salida, **entonces** la respuesta se descarta y se muestra el mensaje de no disponible.
- **HU-16.C7 · Prompt injection en los datos** (negativo). **Dado** un nombre que intenta cerrar el bloque de datos, **cuando** se arma el pedido al modelo, **entonces** el texto queda neutralizado dentro de un único bloque de datos.
- **HU-16.C8 · Proveedor lento** (borde). **Dado** el proveedor tarda más que el límite, **cuando** pido una sugerencia, **entonces** el gateway corta antes de los 5 s con 504 y el backend no espera más de 5 s.

Los casos de evaluación con un modelo real (EV-01 a EV-05) están en [ia.md](ia.md) y en la parte 7 del documento de testing.

## 4. Reglas de negocio transversales

| Regla | Dónde se ve |
|---|---|
| El carrito dura **5 minutos** desde que se crea y **no reserva cupo** | HU-03, HU-04 |
| Una entrada = un QR firmado, válido **una sola vez** | HU-03, HU-11 |
| Un evento publicado solo admite cambios que **amplían** (más cupo, más categorías) | HU-08 |
| Lo que alguien puede hacer en una productora depende de su **tarea en esa productora** | HU-08, HU-10, HU-11 |
| No se guardan datos de tarjeta | HU-03, HU-04 |
| La factura se genera después de confirmar la venta y nunca la frena | HU-15 |
