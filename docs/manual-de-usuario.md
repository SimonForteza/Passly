# Manual de usuario de Passly

Passly es una plataforma para **comprar entradas** a eventos y para que las **productoras** los
publiquen y controlen el ingreso. Este manual tiene una sección por tipo de usuario: buscá la que
te corresponde.

> Las capturas son de la app real con datos de ejemplo (Aurora Producciones, Nocturna Live y sus
> eventos). Los pagos de este entorno son de prueba: **no se cobra dinero real**.
>
> **Versión entregable (30/11):** [`entrega-final/Passly_Manual_de_Usuario_Grupo2.pdf`](entrega-final/Passly_Manual_de_Usuario_Grupo2.pdf),
> armado en LaTeX con capturas nuevas (`entrega-final/latex/manual/`). Este archivo dice lo mismo en Markdown.

**Contenido**

1. [Para quien compra entradas](#1-para-quien-compra-entradas)
2. [Para quien organiza eventos](#2-para-quien-organiza-eventos)
3. [Para quien controla el ingreso](#3-para-quien-controla-el-ingreso)
4. [Para el administrador](#4-para-el-administrador)
5. [Problemas frecuentes](#5-problemas-frecuentes)

---

## Cambiar el tema de la pantalla

En la barra de arriba hay dos botones: **Oscuro** (luna), que es el de siempre, y **Claro** (sol). Tocá el que prefieras: la pantalla cambia en el momento, sin recargar.
En el panel de organización, los mismos botones están abajo, en el menú lateral.

La elección queda guardada en ese navegador. Si usás otro dispositivo o una ventana privada, vas a
ver el tema Oscuro. Las pantallas de resultado del control de ingreso (verde, amarillo y rojo) se
ven igual en los dos temas.

---

## 1. Para quien compra entradas

### 1.1 Encontrar un evento

1. Entrá a Passly. La pantalla inicial es la **cartelera**, con los próximos eventos de todas las
   productoras.
2. Para encontrar uno, escribí el nombre o el lugar en **Buscar**, o elegí una **Productora**.
3. Tocá **Ver entradas** en el evento que te interese.

![Cartelera](manual/img/01-cartelera.png)

Si te pasaron el **link** de un evento, al abrirlo llegás directo a su página. Desde el nombre
de la productora podés ver su página, con todos sus eventos:

![Página de una productora](manual/img/03-pagina-productora.png)

### 1.2 Comprar una entrada

1. En la página del evento, usá **+** y **−** para elegir cuántas entradas querés de cada tipo
   (por ejemplo, General o VIP). Abajo ves el total.
2. Tocá **Continuar al pago**. Si no ingresaste a tu cuenta, el botón dice **Continuar como
   invitado** (ver 1.3).

   ![Elegir entradas](manual/img/02-detalle-evento.png)

3. En **Datos y pago**, revisá el resumen de la derecha y completá los datos de la tarjeta:
   número, titular, vencimiento y código de seguridad.
4. Tocá **Pagar**. Arriba ves cuánto tiempo te queda: **tenés 5 minutos** para completar el pago.

   ![Pago](manual/img/05-checkout.png)

5. Listo: aparece **Compra confirmada** con **un código QR por cada entrada**. Debajo del total ves
   el estado de tu **factura**: "en trámite", "emitida por AFIP" con su CAE, o el motivo si AFIP la
   rechaza (tu compra sigue siendo válida). Cuando se emite, te llega un mail con un **comprobante en PDF**.

   ![Compra confirmada](manual/img/07-compra-confirmada.png)

> **Importante:** elegir entradas **no las reserva**. Si se agotan mientras pagás, la compra no
> se confirma y no se te cobra.

### 1.3 Comprar sin crear una cuenta

1. Elegí tus entradas y tocá **Continuar como invitado**.
2. Completá tu **nombre** y tu **email**, y después los datos de la tarjeta.
3. Al pagar, ves tus entradas en pantalla y además te llega un **mail con un enlace privado** a tu
   compra. Guardalo: es la forma de volver a ver tus QR.

![Compra como invitado](manual/img/21-checkout-invitado.png)

¿Preferís usar tu cuenta? Tocá **Ingresar y continuar con mi cuenta**. Después de ingresar,
volvés a tu compra con las mismas entradas elegidas.

![Ingresar sin perder la selección](manual/img/22-login-con-retorno.png)

### 1.4 Crear una cuenta

1. Tocá **Ingresar** y después **Crear una**.
2. Completá nombre, email y contraseña.
3. Si venías de un evento, volvés a ese evento con la sesión iniciada.
4. Te llega un **mail para confirmar tu email**: abrí el enlace.

![Registro](manual/img/04-registro.png)

### 1.5 Dónde ver mis entradas y los QR

1. Tocá **Mis entradas** en el menú.
2. Tus compras están separadas en **Próximas** y **Pasadas**. Tocá una para ver sus entradas.
3. Cada entrada tiene su QR. Con **Descargar QR** lo guardás como imagen en el celular.
4. En la puerta, **mostrá un QR por persona**. Cada uno sirve para entrar **una sola vez**.

![Mis entradas](manual/img/08-mis-entradas.png)

### 1.6 Recibir las entradas por mail

Cuando comprás **con tu cuenta**, además de verlas en **Mis entradas**, te llega un mail con
**una imagen de QR por entrada**, para tenerlas en el celular aunque no entres a la web. Si
compraste como invitado, el mail trae en cambio un **enlace privado** a tu orden (ver 1.3).

![Mail con las entradas](manual/img/27-mail-entradas.png)

### 1.7 Si cancelan un evento al que vas

Si la productora cancela el evento, te llega un mail que lo avisa, con el nombre, la fecha, el
lugar y tu número de orden. El evento deja de aparecer en la cartelera y su enlace muestra que fue
cancelado. **Passly no devuelve el dinero:** para el reintegro, comunicate con la productora.

![Mail de cancelación](manual/img/28-mail-cancelacion.png)

Si compraste como invitado y perdiste el mail, entrá a **Mis entradas** sin iniciar sesión, ingresá el número de
orden y el email de la compra, y te mandamos un enlace nuevo. El anterior deja de funcionar.

---

## 2. Para quien organiza eventos

### 2.1 Crear tu productora

1. Tocá **Organizar eventos** → **Crear mi productora**. Si no tenés cuenta, te pide crear una o
   ingresar, y después volvés al formulario.
2. Completá el **nombre comercial**. CUIT, descripción y logo son opcionales.
3. Al guardar, quedás como **dueño** y llegás al **Resumen** de tu productora.

![Panel de la productora](manual/img/09-panel-productora.png)

Si ya tenés una productora, entrás desde **Panel de organización**. Arriba podés cambiar de
productora si trabajás en más de una.

### 2.2 Crear un evento

1. En tu productora, entrá a **Eventos** → **Crear evento**.
2. Completá nombre, descripción, fecha y hora, y lugar.
3. Agregá al menos un **tipo de entrada**, con nombre, precio y cantidad disponible (cupo).
4. Tocá **Guardar borrador**. El evento queda guardado pero **todavía no se ve en la cartelera**.

![Crear evento](manual/img/11-crear-evento.png)

**¿No sabés qué poner en la descripción?** Escribí el nombre del evento (y, si querés, algunas
ideas en la descripción) y tocá **Sugerir descripción con IA**. La propuesta aparece aparte:
tocá **Usar esta descripción** para pasarla al campo, o **Descartar**. Nunca se guarda sola, así
que revisala antes de guardar. Si el asistente no está disponible, te avisa y podés escribir la
descripción a mano igual.

![Sugerencia del asistente](manual/img/24-sugerencia-ia.png)

*En la captura, el texto lo generó un proveedor de IA de prueba; con el real, la sugerencia describe el evento.*

![Eventos de la productora](manual/img/10-eventos-de-productora.png)

### 2.3 Revisar y publicar

1. Abrí el borrador. Podés **Editar evento** las veces que quieras, o mirar la **Vista previa**
   para verlo como lo va a ver el público.
2. Cuando esté listo, tocá **Revisar y publicar**.
3. Revisá los datos y tocá **Publicar evento**. Desde ese momento aparece en la cartelera y se
   pueden comprar entradas.

![Revisar y publicar](manual/img/13-revisar-y-publicar.png)

> **Después de publicar** ya no podés cambiar el nombre, la fecha, el lugar ni los tipos de
> entrada existentes, para no perjudicar a quien ya compró. **Sí podés** sumar más cupo o
> agregar tipos de entrada nuevos.

### 2.4 Compartir el link de tu evento

1. Abrí el evento publicado desde **Eventos**.
2. Tocá **Copiar enlace público**.
3. Pegalo donde quieras: Instagram, WhatsApp, un mail. Quien lo abra llega directo a la compra.

![Copiar enlace público](manual/img/14-gestion-publicado-copiar-link.png)

### 2.5 Sumar personas a tu productora

Solo el **dueño** puede invitar.

1. Entrá a **Equipo**.
2. Escribí el **email** de la persona y elegí su tarea:
   - **Staff**: puede crear, editar y publicar eventos de la productora.
   - **Validador**: solo puede controlar el ingreso en la puerta.
3. Tocá **Enviar invitación**. Le llega un mail con un enlace que dura **siete días**.
4. La persona acepta ingresando con la **misma cuenta de ese email**. Después aparece en
   **Integrantes**.

![Equipo](manual/img/15-equipo.png)

Desde **Invitaciones** podés ver si la invitación ya se aceptó, reenviarla o cancelarla.

### 2.6 Poner la portada del evento

La portada es la imagen de la tarjeta del evento en la cartelera.

1. Al crear el evento, o después desde su gestión, en **Portada del evento**, arrastrá la imagen o
   tocá **Elegir imagen**.
2. Sirven **JPG, PNG o WebP** de hasta **2 MB**. La ideal mide 1080 × 1350 (vertical, 4:5).
3. Podés **Cambiar** o **Quitar** la portada, aunque el evento ya esté publicado. Sin portada, la
   tarjeta muestra el nombre del evento sobre un fondo de color.

![Portada del evento](manual/img/25-portada-del-evento.png)

### 2.7 Cancelar un evento

1. Abrí el evento desde **Eventos** y tocá **Cancelar evento**.
2. Leé el aviso y tocá **Sí, cancelar evento**. **No se puede deshacer.**
3. El evento sale de la cartelera y no se venden más entradas. **Cada persona que compró recibe un
   mail** avisando la cancelación (ver 1.7). Los reintegros los resuelve la productora: Passly no
   devuelve el dinero.

![Cancelar evento](manual/img/26-cancelar-evento.png)

---

## 3. Para quien controla el ingreso

Esta pantalla está pensada para usarse **desde el celular** en la puerta del evento.

1. Ingresá con tu cuenta y tocá **Validar entradas** en el menú.
2. Elegí el **evento** que estás controlando.
3. Tocá **Activar cámara** y apuntá al QR de la entrada. Si la cámara no anda, pegá el contenido
   de la entrada en **Ingreso manual del QR** y tocá **Validar entrada**.

   ![Validar entradas](manual/img/16-validar-inicio.png)

4. La pantalla te dice qué hacer:

| Resultado | Qué significa | Qué hacer |
|---|---|---|
| ![Válido](manual/img/17-validar-valido.png) | **Válido**: la entrada es correcta y es la primera vez que se usa | Dejar pasar |
| ![Ya usado](manual/img/18-validar-ya-usado.png) | **Ya usado**: esa entrada ya entró, a la hora indicada | No dejar pasar |
| ![Inválido](manual/img/19-validar-invalido.png) | **Inválido**: el QR no es una entrada de Passly o fue modificado | No dejar pasar |

También puede aparecer **Otro evento**: la entrada es real pero de otra fiesta. Revisá haber
elegido el evento correcto.

5. Después de 3 segundos la pantalla vuelve a escanear sola. También podés tocar **Validar
   siguiente entrada**.

> Solo podés validar eventos de las productoras que te invitaron como validador o staff.

### 3.1 Con la app del celular

También podés validar con la **app Passly Validador** para Android, que usa la cámara del celular.
Está pensada para usarse con el celular en vertical.

1. Instalá la app (te la pasa quien administra Passly).
2. Ingresá con tu email y contraseña. La app ya sabe a qué servidor conectarse: no hay que configurar nada.
3. Elegí el evento y apuntá la cámara al QR.
4. El resultado es el mismo que en la web: **Válido**, **Ya usado**, **Otro evento** o **Inválido**.
   Si la cámara no puede leer el QR, usá el ingreso manual.

---

## 4. Para el administrador

El administrador da de alta cuentas con permisos especiales. Las cuentas de comprador las crea
cada persona desde el registro.

1. Ingresá y abrí tu nombre en el menú (**Mi perfil**).
2. En **Alta de usuario (admin)**, completá nombre, email y contraseña, y elegí el **rol**:
   organizador, validador o administrador.
3. Tocá **Crear usuario**.

![Alta de usuarios](manual/img/20-admin-alta-usuarios.png)

---

## 5. Problemas frecuentes

### "Tu carrito venció"

Tenés **5 minutos** desde que elegís las entradas para pagar. Si pasan, la selección se descarta
y **no se te cobra nada**. Tocá **Volver a elegir entradas** y empezá de nuevo.

![Carrito vencido](manual/img/23-carrito-vencido.png)

### "El pago fue rechazado"

Aparece el aviso **Pago rechazado**: la tarjeta no fue aprobada. **No se te cobró nada** y tus
entradas siguen elegidas. Tocá **Probar de nuevo**, revisá los datos o usá otra tarjeta, y tocá
**Reintentar pago**. Mientras se procesa un pago, el botón muestra una ruedita: no cierres la página.

![Pago rechazado](manual/img/06-pago-rechazado.png)

### El pago no responde

Si el servicio de pagos no contesta, Passly te avisa que no está disponible. No se crea ninguna
compra: esperá unos minutos y volvé a intentar.

### En la puerta me dicen "Ya usado"

Cada QR sirve **una sola vez**. Si compraste varias entradas, cada persona tiene que mostrar
**su** QR. Si nunca entraste y aparece "Ya usado", alguien usó una copia de tu entrada:
contactá a la productora con tu número de orden.

### No me llegó el mail de la compra (compra como invitado)

Revisá la carpeta de spam. Si no está, entrá a **Mis entradas** sin iniciar sesión, ingresá el número de orden y el
email de la compra, y pedí un enlace nuevo.

### No me llega la invitación a una productora

Pedile al dueño que revise el email en **Equipo → Invitaciones** y que la reenvíe. Para
aceptarla tenés que ingresar con una cuenta de **ese mismo email**.

### El asistente de IA no sugiere nada

Si aparece "No pudimos sugerir una descripción", el asistente no está disponible en ese momento.
No pasa nada: escribí la descripción a mano y guardá el evento igual.

### ¿Puedo probar sin gastar dinero?

En este entorno los pagos son de prueba. Usá la tarjeta **4242 4242 4242 4242**, con cualquier
vencimiento futuro y cualquier código de seguridad. La **4000 0000 0000 0002** simula un rechazo.

También funcionan las tarjetas de prueba de Mercado Pago. Con ellas, el **titular** decide el
resultado: **APRO** aprueba el pago y **OTHE** lo rechaza.

| Tarjeta | Número | Vencimiento | Código |
|---|---|---|---|
| Mastercard | 5031 7557 3453 0604 | 11/30 | 123 |
| Visa | 4509 9535 6623 3704 | 11/30 | 123 |
