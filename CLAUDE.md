# CLAUDE.md — Passly

> Memoria persistente del proyecto. Se lee al inicio de cada sesión de Claude Code.
> Actualizar cuando se tome una decisión de arquitectura. El detalle largo va en
> `docs/`; acá queda solo lo esencial y las razones.

---

## 1. Qué es Passly

Plataforma de **venta y validación de entradas para eventos** (tipo Passline).
Un comprador adquiere entradas online, el sistema cobra a través de una pasarela
externa, emite un ticket con **QR único firmado criptográficamente**, y en la
puerta del evento un validador escanea ese QR y lo marca como usado, impidiendo
todo doble uso.

Es el **TP Integrador de Desarrollo de Aplicaciones II** (3.4.218, comisión
Lunes TM, 2.º cuatrimestre 2026).

> **Qué falta y para cuándo: [`docs/plan-entregas.md`](docs/plan-entregas.md)** (actualizado el
> 14/11 con la consigna nueva del profe: 2.ª entrega **16/11** y **entrega final única el 30/11**,
> con el tag `v1.0-final` (y `v1.0-testing`, el nombre del PDF de criterios, sobre el mismo commit); la fecha del 07/12 que figuraba antes no existe). Ese archivo manda sobre el cronograma y el checklist de este documento.

**Lo que se evalúa no es la cantidad de código sino la calidad de las decisiones
de arquitectura y la capacidad de defenderlas oralmente.** Cada integrante debe
poder explicar cualquier parte del sistema, no solo la que programó. Un sistema
técnicamente simple pero bien justificado rinde mejor que uno más grande con
decisiones improvisadas.

### Visión de producto (acordada por el equipo el 18/10)

Esta es la definición de **qué tiene que hacer Passly terminado**. Todo issue nuevo se mide
contra esta lista; si una tarea no acerca el sistema a alguno de estos cinco recorridos, no es
prioridad.

1. **La productora crea y publica eventos** desde su backoffice, y obtiene un **link
   compartible** de cada evento para difundirlo (redes, WhatsApp, etc.).
2. **Comprador que llega por el link de una productora:** abre el link, ve el evento y compra
   ahí mismo. Si no tiene sesión, se registra o inicia sesión y **vuelve al mismo evento**, sin
   perder dónde estaba.
3. **Comprador que entra a la página sin link:** ve la **cartelera** con los eventos
   disponibles de todas las productoras, elige uno y lo compra si quiere.
4. **Compra con pasarela de pagos integrada:** el comprador paga con tarjeta en el checkout, el
   cobro pasa por `ServicioDePagos` (Adapter REST), y la compra confirmada **genera un ticket con
   QR firmado por cada entrada**.
5. **Validación en el ingreso:** un validador de la productora escanea el QR en la puerta;
   el sistema verifica la firma, que el ticket sea de un evento de esa productora y que no se
   haya usado antes, y lo marca como usado.

**Brecha entre la visión y el código (relevada el 18/10 sobre `main`):**

| Recorrido | Estado | Qué falta | Issue |
|---|---|---|---|
| 1. Crear y publicar | ✅ backend + web | ~~Botón "copiar link" en el backoffice~~ ✅ PAS-25 | ~~PAS-25~~ |
| 2. Llegar por link | ✅ backend + web | ~~`GET /api/eventos/{id}` devuelve también borradores~~ ✅ PAS-25 (borrador → 404 salvo para quien lo gestiona); ~~el registro no vuelve al evento de origen~~ ✅ PAS-25; ~~no hay página pública de la productora~~ ✅ PAS-26 (`/productoras/{id}`) | ~~PAS-25~~, ~~PAS-26~~ |
| 3. Cartelera | ✅ backend + web | ~~Búsqueda/filtro por productora en la UI~~ ✅ PAS-26 (búsqueda por nombre o lugar; filtro `?productora=` en la URL) | ~~PAS-26~~ |
  | 4. Pago integrado + QR | ✅ | La compra autenticada y la invitada usan la pasarela de prueba, muestran errores de pago y conservan la tarjeta solo en memoria; cada entrada genera un QR. | ~~PAS-29~~, ~~PAS-30~~ |
  | 5. Validación | ✅ | Accesos valida QR con uso único atómico y pantalla web responsive. | ~~PAS-31~~ |

Para el Checkpoint 2 además: ~~diagrama SOA (PAS-27)~~ ✅ `docs/integraciones.md`, ~~doc funcional + manual + Figma (PAS-28)~~ ✅ `docs/funcional.md`, `docs/manual-de-usuario.md` y
~~el proceso async real con Artemis (PAS-32)~~ ✅. Los cinco recorridos de la visión están cerrados.
**Lo que sigue ya no es producto sino la consigna nueva** (JWT, State, ADR por patrón, SOAP,
tópico, resiliencia, IA y testing): está en [`docs/plan-entregas.md`](docs/plan-entregas.md),
issues PAS-33 a PAS-40 para el 16/11. **Cada issue, al cerrarse, actualiza ese plan y la §9.**

### Alta de productoras, invitaciones y compra como invitado (18/10)

- Cualquier cuenta puede crear una productora. El alta la hace dueña y habilita capacidad de organizador dentro de la misma transacción; el registro público general sigue creando compradores.
- Los dueños invitan por email a STAFF o VALIDADOR. El enlace dura siete días, admite una aceptación y requiere iniciar sesión con el email invitado. La cola `notificaciones.correo` guarda entrega pendiente y reintentos; Docker Compose levanta Mailpit (`http://localhost:8025`, SMTP local `:1025`). En producción se configura `PASSLY_SMTP_*`.
- Una compra sin cuenta conserva su carrito en la sesión, cobra con `ServicioDePagos` usando tarjeta de prueba (igual que el checkout autenticado), emite los mismos QR y manda un enlace privado de orden. Los datos de tarjeta no se guardan. El enlace dura hasta 30 días después del último evento. Se puede reemplazar desde la pantalla de recuperación; número de orden y email se responden de forma genérica y con límite por hora.
- Las órdenes de cuenta conservan su comprador. Órdenes y tickets invitados guardan `comprador_id` nulo; la orden mantiene nombre y email históricos. El acceso privado guarda solamente el hash del token. El intento usa `Idempotency-Key`; estados ambiguos no vuelven a cobrar automáticamente y necesitan conciliación.
- La migración aditiva del 18/10 (`20261018-altas-invitados.sql`) quedó absorbida en `db/migration/V1__esquema_inicial.sql` cuando el esquema pasó a Flyway (PAS-48, 28/11).

### Enlaces

| Recurso | URL |
|---|---|
| **Repositorio** | https://github.com/SimonForteza/Passly |
| Spring Boot — documentación | https://docs.spring.io/spring-boot/index.html |
| Spring Modulith — documentación | https://docs.spring.io/spring-modulith/reference/index.html |
| Supabase — documentación | https://supabase.com/docs |
| **Figma — prototipo navegable** | https://www.figma.com/proto/aQFl7PEjpuIVy9DjmbPJ3W/Passly?node-id=4-3&starting-point-node-id=4%3A3 (páginas "Web — Passly" y "App - Passly"; archivo: https://www.figma.com/design/aQFl7PEjpuIVy9DjmbPJ3W/Passly) |

> Ante una duda de API, configuración o versión, consultar la documentación
> oficial antes de asumir. Spring Modulith y Supabase evolucionan rápido y el
> conocimiento previo puede estar desactualizado.

---

## 2. Forma del sistema

Passly es **un backend y dos clientes**.

- **Backend — el corazón del TP.** Doce módulos Java sobre Spring Boot (diez de negocio, `mensajeria` y `seguridad`).
  No es una página web: es un servidor que expone APIs (REST + un SOAP).
  Lógica pura, sin pantallas.
- **App web** — la usan el **comprador** (compra entradas) y el **organizador**
  (administra eventos y ve reportes). Es el medio para demostrar que el backend
  funciona. Lo visual suma, pero no es donde se juega la nota.
- **App móvil** — solo el **validador**. Escanea QR en la puerta del evento.
  El uso de la cámara justifica naturalmente que sea mobile y no web.
  **Para el Checkpoint 2 (19/10)** la validación se resuelve con una **pantalla web
  responsive** dentro de `frontend/` (cámara del navegador + ingreso manual del código), que
  consume la misma API REST que después va a usar la app móvil. **Desde el 16/11 existe la app
  React Native** (`app-validador/`, Expo SDK 58, APK compilado local): login, elegir evento,
  escanear con la cámara nativa e ingreso manual. **No sumó ningún endpoint**: usa los mismos
  cuatro que la web (`/api/auth/login`, `/api/productoras/mias`, `/api/eventos?productora=`,
  `/api/accesos/validaciones`), lo que prueba que la API no cambia entre una y otra. **Desde el 30/11 la app
  se conecta sola a Railway por HTTPS:** quien valida solo escribe email y contraseña. La URL queda
  fija al compilar (`app-validador/src/config.ts`, cambiable con `EXPO_PUBLIC_PASSLY_API_URL`), el
  APK de release rechaza HTTP plano (`usesCleartextTraffic: false`) y el token vive solo en memoria.
  La web `/validar` queda como plan B.

### Recorrido end-to-end

Este único flujo toca casi todo el checklist y es el que se demuestra en vivo:

```
App web → REST → ServicioDeVentas
  ├─ carrito temporal de entradas (componente stateful)
  ├─ cobro vía pasarela de pago (REST saliente)
  └─ [TRANSACCIÓN DECLARATIVA]
       descuento de cupo → registro de la orden → emisión de tickets
            │
            ├─ publica en COLA P2P  → ServicioDeFacturacion → AFIP (SOAP)
            └─ publica en TÓPICO    → ServicioDeNotificaciones (mail)
                                    → ServicioDeAccesos (precarga validación)

En el evento: App móvil → REST → ServicioDeAccesos → marca el ticket como usado
```

**Detalle importante para la defensa:** la facturación contra AFIP queda
**fuera** de la transacción, a propósito. Meter una llamada a un sistema externo
lento dentro de un `@Transactional` mantiene la fila de la base bloqueada y
además no es rollbackeable. Por eso la venta se confirma en la transacción y la
factura sale por cola, con reintento. Si preguntan "¿qué pasa si AFIP está caído
a mitad del flujo?", la respuesta es que la venta ya está confirmada y el mensaje
se reintenta desde la cola.

---

## 3. Stack

| Necesidad | Tecnología | Por qué |
|---|---|---|
| Plataforma | **Spring Boot 4.1.3 / Java 21** | Habilitado explícitamente por la cátedra. Su contenedor administra ciclo de vida, scopes, transacciones y seguridad de forma declarativa |
| Modularización | **Spring Modulith 2.1.3** | Verifica automáticamente las fronteras entre componentes y genera diagramas desde el código |
| Persistencia | **Supabase (PostgreSQL)** | Postgres gestionado, compatible con JPA, con soporte nativo de esquemas |
| Acceso a datos | **Spring Data JPA + Hibernate** | Patrón DAO y transacciones declarativas |
| Mensajería | **ActiveMQ Artemis (Docker)** | Broker JMS nativo, alineado con la Unidad V |
| SOAP | **Spring Web Services + JAXB** | Generación y consumo de contratos WSDL |
| Seguridad | **Spring Security** (+ OAuth2 Resource Server) | Autorización por rol declarativa. Autenticación: **JWT HS256** emitido por `POST /api/auth/login` (PAS-33; HTTP Basic hasta la O1). El frontend pasa a Bearer en PAS-34 |
| Build | **Maven** | — |
| App web | **React + Vite + TypeScript** (implementado, PAS-14) | Consume el backend por REST. Responsive obligatorio |
| App móvil | **React Native + Expo** (`app-validador/`, 16/11) | Cámara para escaneo de QR. Debe adaptarse a distintos tamaños y orientaciones |

**Nota de versión (post-31/08):** el scaffold inicial se armó sobre Spring Boot 4.1.1 /
Spring Modulith 2.1.1. Es la combinación correcta según la matriz de compatibilidad oficial
(Modulith 2.x está alineado con Boot 4.x; Modulith 1.4.x lo está con Boot 3.5.x, no con 3.x en
general), pero difiere de lo que decía esta tabla en el informe entregado el 31/08. Si lo
preguntan: la versión se verificó contra la documentación oficial antes de fijarla, no se
copió de memoria, y el par 4.1.1 / 2.1.1 es consistente entre sí. **28/11 (PAS-49):** se subió a 4.1.3 / 2.1.3 (parches de la misma línea) porque Trivy detectó en el jar Tomcat 11.0.24 (4 CVE críticas) y Jackson 3.1.5 (5 altas); 4.1.3 trae Tomcat 11.0.27 y Jackson 3.1.8, ya corregidos.

**Por qué Artemis y no RabbitMQ:** la Unidad V es JMS específicamente. Artemis
y ActiveMQ Classic hablan JMS nativo; RabbitMQ implementa AMQP y obligaría a una
capa de compatibilidad que después hay que explicar. Levantarlo en Docker (y no
embebido) es más defendible: la consigna pide mostrar el broker configurado y
funcionando.

### Trampas conocidas de Supabase

- **Conectarse al puerto 5432, no al 6543.** El 6543 es PgBouncer en modo
  transacción, que rompe prepared statements de JPA y puede romper las
  transacciones multipaso, que son justamente lo que hay que demostrar. Si
  aparecen errores raros, agregar `prepareThreshold=0` a la URL JDBC.
- **No usar la API REST autogenerada de Supabase (PostgREST) como "la integración
  REST".** Sería el frontend pegándole directo a la base, salteándose todos los
  componentes: la negación del TP. La integración REST es la pasarela de pago.
- **Supabase Auth no reemplaza la seguridad declarativa.** Puede usarse como
  proveedor de identidad, pero la autorización por rol tiene que estar en el
  backend con Spring Security y anotaciones, porque eso es lo que se evalúa.

---

## 4. Arquitectura

### 4.1 Regla de oro

**Rebanadas verticales, no capas horizontales.** Se termina un componente
completo (sus tres capas, desplegado y andando) antes de arrancar el siguiente.
La unidad de avance es "un componente que funciona", no "una capa a medias en
todos".

**Todo tiene que correr en vivo.** En cada entrega se muestra la app funcionando,
no diagramas ni código sin ejecutar. Nada de demos falseadas.

### 4.2 Paradigma: monolito modular, no monolito ni microservicios

El backend se despliega como **un único artefacto**, pero eso no lo hace un
monolito. Lo que define el paradigma es dónde están las fronteras y qué las hace
cumplir.

- **Monolito:** cualquier clase accede a los internos de cualquier otra; la
  separación en paquetes es convención sin mecanismo.
- **Monolito modular (lo nuestro):** cada componente publica una interfaz y
  encapsula su implementación, sus entidades y su acceso a datos. La frontera es
  el contrato, no el proceso.
- **Microservicios:** proceso autónomo por servicio, base privada, comunicación
  solo por red. Se gana autonomía de despliegue; se pierden las transacciones
  declarativas.

**Por qué no microservicios:** el flujo crítico (retener → cobrar → emitir) tiene
que ser transaccional, y la consigna exige transacciones declarativas en un flujo
multipaso. Distribuir en procesos obligaría a reemplazar eso por una saga con
compensación: todo el costo de una arquitectura distribuida sin ninguno de sus
beneficios. Está escrito: [ADR-001](docs/adr/).

### 4.3 Estructura de paquetes

Un paquete por componente. Lo público en la raíz, todo lo demás en `internal`.

Estructura **real** de `eventos`, que sirve de **plantilla** para los demás componentes. Los
internos están divididos en tres sub-paquetes que reflejan las capas de §4.5 —
`web` / `negocio` / `datos`:

```
com.passly/
├── PasslyApplication.java              ← arranque Spring Boot
├── eventos/                            ← componente de referencia (plantilla)
│   ├── EventoService.java              ← interfaz, public (el contrato)
│   ├── EstadoEvento.java               ← enum public (BORRADOR / PUBLICADO)
│   ├── EventoNoEncontradoException.java          ┐ excepciones públicas
│   ├── TipoEntradaNoEncontradoException.java      │ del contrato
│   ├── TransicionDeEstadoInvalidaException.java   ┘
│   ├── dto/
│   │   ├── package-info.java           ← @NamedInterface("dto")
│   │   ├── EventoDTO.java
│   │   ├── TipoEntradaDTO.java
│   │   ├── DisponibilidadDTO.java
│   │   ├── CrearEventoRequest.java
│   │   └── CrearTipoEntradaRequest.java
│   └── internal/
│       ├── CargaDeDatosDemo.java       package-private, @Profile("demo") — seeder
│       ├── negocio/
│       │   ├── EventoServiceImpl.java  package-private (movido acá en el refactor)
│       │   └── EventoMapper.java       package-private
│       ├── web/
│       │   ├── EventoController.java   package-private
│       │   └── ManejadorDeErrores.java package-private (@RestControllerAdvice)
│       └── datos/
│           ├── EventoRepository.java   public (ver nota de visibilidad)
│           ├── Evento.java             entidad JPA, public (ídem)
│           ├── TipoEntradaRepository.java  public
│           └── TipoEntrada.java        entidad JPA, public
```

> **Nota:** `EventoServiceImpl` ya no cuelga suelto de `internal/` — vive en
> `internal/negocio/` (commit `refactor(eventos): mover la capa de negocio a
> internal/negocio/`). Sigue siendo package-private; ver la nota de visibilidad
> más abajo sobre por qué eso obliga a que `datos/` sea `public`.

**Ya implementado con esta misma estructura:** `usuarios/` (PAS-5) — mismas capas
`web`/`negocio`/`datos`, DTOs con `@NamedInterface`, impl package-private. Suma además un
`@Bean PasswordEncoder` propio en `internal/negocio/` (BCrypt) para guardar la credencial
hasheada; ver §9. `productoras/` (PAS-13) — ídem, con `RolEnProductora` en la raíz como
parte del contrato [corregido: esta línea decía "PAS-7", que en realidad es
`ServicioDePagos`]. Y `pagos/` (PAS-7) — Adapter REST hacia la pasarela de pago externa,
sin dependencias salientes a otros componentes de Passly (`allowedDependencies = {}`); ver
§9.

**`ventas/` (PAS-8) — el componente stateful, con una variación real sobre la plantilla.**
Mismas capas, pero `internal/negocio/` suma dos colaboradores que `eventos` no necesita:

```
ventas/
├── VentaService.java                        ← interfaz, public (el Facade)
├── CarritoVencidoException.java             ┐
├── CarritoVacioException.java               │ excepciones públicas
├── CarritoDeOtroCompradorException.java     │ del contrato
├── PagoRechazadoException.java              │
├── OrdenNoEncontradaException.java          ┘
├── dto/                                     ← @NamedInterface("dto")
│   ├── CarritoDTO.java, ItemDeCarritoDTO.java, AgregarItemRequest.java
│   └── OrdenDTO.java, ItemDeOrdenDTO.java, CompradorDeOrdenDTO.java
└── internal/
    ├── negocio/
    │   ├── CarritoDeCompra.java     @Component @SessionScope — EL STATEFUL (§4.7)
    │   ├── VentaServiceImpl.java    package-private, SIN @Transactional de clase (§4.11)
    │   ├── ConfirmacionDeCompra.java  package-private, @Transactional acá (§4.11)
    │   ├── PasarelaDePago.java        interfaz package-private — el Port (§4.9)
    │   ├── PasarelaDePagoReal.java    el Adapter (PAS-29), delega a `PagoService`
    │   ├── ComprobanteDeCobroDTO.java  package-private, no cruza la frontera del módulo
    │   └── VentaMapper.java
    ├── web/
    │   ├── VentaController.java
    │   └── ManejadorDeErroresDeVentas.java
    └── datos/
        ├── Orden.java, ItemOrden.java     entidades JPA, public
        └── OrdenRepository.java
```

No depende de `productoras`: el nombre comercial del organizador ya viaja dentro de
`EventoDTO.organizador`, así que declarar esa arista sería sumar una dependencia sin uso. Su
`package-info` declara `{"eventos", "eventos :: dto", "usuarios", "usuarios :: dto", "tickets",
"tickets :: dto", "pagos", "pagos :: dto"}` (las dos últimas, agregadas en PAS-20 y PAS-29
respectivamente).

**Cada módulo suma un `package-info.java` en su raíz** con
`@ApplicationModule(allowedDependencies = ...)`, que declara de qué otros componentes puede
depender. No es decorativo: el build falla si aparece una dependencia no declarada (§4.4).

**Más un paquete que no es un componente de negocio:** `demo/`, con los datos de
demostración. Vive fuera de los módulos porque sembrar un evento de una productora exige
actuar como alguien de esa productora, y Eventos no puede consultar Usuarios — un seeder
adentro de Eventos habría necesitado justamente la dependencia que el diseño evita. Los
datos de demo son un **cliente** del sistema, como la app web, y usan solo contratos
públicos; que alcancen para operar todo el sistema prueba que esos contratos están
completos.

**Notificaciones implementado como cola de correo (18/10):** `notificaciones/` guarda cada mail
en `notificaciones.correo` dentro de la transacción que lo origina (invitaciones, compra como
invitado) y un worker `@Scheduled` lo envía por SMTP con reintentos. **Todavía no es suscriptor
del tópico `ticket.emitido`**, que no existe (ver `docs/plan-entregas.md`, 30/11).

**Accesos implementado (PAS-31):** `AccesoService`, `dto/` con NamedInterface e `internal/{web,negocio,datos}`. Su package-info permite tickets, tickets :: dto, eventos, eventos :: dto y productoras.

**Facturacion implementada parcialmente (PAS-32):** contrato publico y `internal/{web,negocio,datos}`; `allowedDependencies = {}`. Ver actualizacion PAS-32 al final.

**Reglas duras:**

1. `EventoServiceImpl` es **package-private**. Spring la instancia por reflexión
   igual; los demás componentes la inyectan por el tipo `EventoService` sin poder
   nombrar la clase concreta.
2. Las **entidades JPA nunca salen del componente**. Las fronteras se cruzan
   siempre con DTOs.
3. **Ningún join entre esquemas de distintos componentes.** Si Ventas necesita el
   precio de un evento, llama a `EventoService.consultarDisponibilidad()`.

**Corrección (post-31/08, tras implementar Eventos):** este árbol tenía dos imprecisiones.

- **`dto/` no es público por default.** Spring Modulith cierra los módulos por defecto: *todo*
  sub-paquete es interno, `dto/` incluido, salvo que se lo marque explícitamente con
  `@org.springframework.modulith.NamedInterface("dto")` en un `package-info.java`. Sin eso, el
  build falla el día que otro componente importe un DTO de Eventos. Con un solo componente
  implementado no se nota — por eso conviene ponerlo desde el primer módulo, no cuando ya duela.
- **`EventoRepository` y `Evento` no pueden ser package-private como decía la regla 1.** La
  visibilidad de paquete de Java **no es jerárquica**: `internal` e `internal.datos` son
  paquetes distintos y no se ven entre sí, así que `EventoServiceImpl` (en `internal`) no puede
  usar una clase package-private de `internal.datos`. Tienen que ser `public`. Eso no debilita
  la frontera: `public` ahí significa "visible dentro del artefacto", no "parte del contrato".
  Quien impone la frontera real es Spring Modulith (§4.4) — si otro componente importa
  `eventos.internal.datos.Evento`, el build falla igual, aunque el compilador de Java lo
  permita. Es un buen argumento para el oral, no un defecto a esconder.

### 4.4 Verificación de fronteras (Spring Modulith)

La visibilidad de Java cubre el acceso directo, pero no impide que alguien
declare un repositorio público por descuido ni evita ciclos de dependencia.
Spring Modulith cierra esa brecha:

```java
@Test
void verificarModulos() {
    ApplicationModules.of(PasslyApplication.class).verify();
}
```

Si un componente accede a los `internal` de otro, o si aparece un ciclo, **el
build falla**. Ese es el argumento fuerte en la defensa: *"la frontera no es una
convención del equipo, está verificada en el build."*

`Documenter` genera además el diagrama de dependencias desde el código, lo que
mantiene la documentación sincronizada con la implementación real.

> **Nota (14/11):** este bloque se escribió con cinco módulos. Hoy son diez (nueve de negocio más
> `seguridad`), más el paquete `demo`. Los `allowedDependencies` vigentes están en el
> `package-info.java` de cada módulo y en el grafo de §4.6. El texto de abajo vale como historia
> del episodio para el oral.
>
> **Estado: el andamiaje ya rinde, con cinco módulos.** El test vive en
> `backend/src/test/java/com/passly/EstructuraDeModulosTest.java` y corre verde
> (4 tests): `noHayViolacionesDeFrontera()`, `usuariosEsLaRaizDelGrafoDeDependencias()`,
> `ventasEsLaCimaDelGrafoYUsuariosLaRaiz()` y `generarDocumentacion()`, que emite los
> diagramas PlantUML/AsciiDoc (`target/spring-modulith-docs/`) con el `Documenter`.
>
> **Dependencias declaradas, no solo verificadas.** Cada módulo tiene un
> `package-info.java` con `@ApplicationModule(allowedDependencies = ...)`. Eventos
> declara `{"productoras", "productoras :: dto"}`, Productoras declara
> `{"usuarios", "usuarios :: dto"}`, Ventas declara
> `{"eventos", "eventos :: dto", "usuarios", "usuarios :: dto"}`, y **Usuarios declara
> `{}`** — que en Modulith significa *ninguna dependencia permitida*, no "sin
> restricciones" (verificado empíricamente; la documentación oficial no cubre ese
> caso). Así "Usuarios es la raíz" pasó de ser una afirmación del informe a una
> condición de compilación.
>
> **El episodio a contar en el oral — y la vez que fue distinta.** Al implementar
> múltiples productoras, Eventos pasó a necesitar Productoras. El build falló con
> `Module 'eventos' depends on ... Allowed targets: none` y siguió rojo hasta que la
> dependencia quedó declarada por escrito. Después falló
> `eventosEsLaRaizDelGrafoDeDependencias()`, que afirmaba algo que había dejado de
> ser cierto. Ninguna de las dos cosas dependió de que alguien las notara en una
> revisión de código. Es reproducible en vivo: comentar cualquiera de esas
> anotaciones y correr `./mvnw test`.
>
> Al agregar Ventas, en cambio, **el build no falló**: sus dependencias hacia Eventos
> y Usuarios ya estaban declaradas desde el primer commit del módulo. Lo que se rompió
> fue la *narrativa* — `elGrafoDeNegocioEsUnaCadena()` seguía afirmando una cadena de
> tres eslabones cuando el grafo ya era acíclico, con Ventas en la cima y dos caminos
> hacia Usuarios. Lo detectó una revisión del archivo, no un test rojo. Es la
> diferencia entre lo que Modulith impone (las aristas permitidas) y lo que sigue
> dependiendo del criterio del equipo (que la documentación describa el grafo real) —
> y vale contar las dos caras en la defensa, no solo la primera.

### 4.5 Capas dentro de cada componente

```
presentación (Controller + DTO) → negocio (Service) → datos (Repository + Entity)
```

- **Presentación:** traduce HTTP a llamadas sobre la interfaz de negocio.
  Sin lógica de dominio, sin conocer entidades.
- **Negocio:** reglas del dominio y límites transaccionales (`@Transactional`).
- **Datos:** patrón DAO sobre Spring Data JPA. Entidades mapeadas al esquema
  propio del componente.

### 4.6 Componentes (10 de negocio — mínimo pedido: 6)

| Componente / Interfaz | Responsabilidad | Estado |
|---|---|---|
| `ServicioDeUsuarios` / `UsuarioService` | Registro y autenticación de compradores, organizadores y validadores. Roles y credenciales | stateless |
| `ServicioDeProductoras` / `ProductoraService` | Identidad comercial de quien publica fiestas y el padrón de quiénes operan en su nombre | stateless |
| `ServicioDeEventos` / `EventoService` | Alta, edición y publicación de eventos. Tipos de entrada, precios y cupos | stateless |
| **`ServicioDeVentas` / `VentaService`** | Orquesta la compra. Mantiene el **carrito (~5 min)** mientras el comprador paga. Es el **Facade** — **implementado (PAS-8)** | **stateful** |
| `ServicioDePagos` / `PagoService` | Adapter REST hacia la pasarela de pago | stateless |
| **`ServicioDeTickets` / `TicketService`** | Emite un ticket por unidad con QR firmado y permite consultarlos por orden — **implementado (PAS-20)** | **stateless** |
| `ServicioDeAccesos` / `AccesoService` | Valida QR en puerta y audita intentos — **implementado (PAS-31)** | stateless |
| `ServicioDeNotificaciones` | Cola de correo con reintentos (invitaciones, compra como invitado, aviso de cancelación) y suscriptor del tópico `ticket.emitido` (mail con las entradas, PAS-41/PAS-51) | stateless |
| `ServicioDeFacturacion` / `FacturacionService` | Consume la cola `orden.pagada` (idempotente, con DLQ) y factura contra AFIP por SOAP con WSDL, Fault y XXE (PAS-50) | stateless |
| `ServicioDeAsistente` / `AsistenteService` | Sugiere la descripción de un evento con IA a través del `ia-gateway` (PAS-57) | stateless |

Además, dos módulos de infraestructura: `mensajeria` (outbox transaccional y despachador hacia Artemis, PAS-51) y `seguridad` (JWT, autorización, Problem Details y contrato OpenAPI).

**Grafo de dependencias:**

| Origen | Destino | Naturaleza |
|---|---|---|
| **Ventas** | **Eventos** | **Síncrona, implementada** — disponibilidad, descuento de cupo |
| **Ventas** | **Usuarios** | **Síncrona, implementada** — datos del comprador en la orden |
| **Ventas** | **Pagos** | **Síncrona, implementada (PAS-29)** — cobro y reversión vía `PagoService`, detrás del Port `PasarelaDePago` (`PasarelaDePagoReal`, §4.9) |
| **Ventas** | **Tickets** | **Síncrona, implementada** — emisión dentro de la transacción |
| Ventas | Facturación | **Asincrónica, implementada** — cola P2P `orden.pagada` (PAS-32) |
| Ventas | Notificaciones | **Síncrona, implementada (18/10)** — encola el correo de la compra como invitado en la misma transacción |
| Productoras | Notificaciones | **Síncrona, implementada (18/10)** — encola el correo de invitación |
| Tickets | Notificaciones, Accesos | **Asincrónica, implementada (PAS-51)** — tópico `ticket.emitido` vía outbox; Accesos precarga la huella del QR y Notificaciones manda el mail con las entradas |
| Tickets, Ventas | Mensajería | Síncrona — registran el evento en el outbox dentro de su transacción |
| Accesos | Tickets | **Síncrona, implementada** — firma, pertenencia al evento y uso único atómico |
| **Eventos** | **Productoras** | Síncrona — quién puede gestionar, y el nombre comercial para la cartelera |
| **Productoras** | **Usuarios** | Síncrona — identidad y rol global al incorporar un miembro |
| **Usuarios** | — | **Sin dependencias salientes** |

**Usuarios, Pagos, Facturación, Asistente y Mensajería son raíces:** no tienen dependencias salientes
(Tickets depende solo de `mensajeria`). El grafo de negocio implementado ya **no es una cadena**: es un grafo
acíclico con `ventas` en la cima, que llega a `usuarios` por dos caminos — directo, y vía
`eventos → productoras → usuarios` — y también depende de Tickets, declarado en los
`package-info` y verificado en cada build (§4.4).

> **Corrección (post-14/09):** el informe del 31/08 decía que *Eventos* era la raíz
> y no tenía dependencias salientes. Era cierto mientras los eventos no tenían
> dueño. Al implementar múltiples productoras dejó de serlo, y lo relevante es que
> el cambio no pasó inadvertido: el build falló hasta declararlo. No es un error a
> esconder — es la mejor evidencia de que la verificación de fronteras sirve.

**Eventos no depende de Usuarios**, y eso es deliberado: la identidad queda detrás
de Productoras, que ya resolvió el cruce de roles al armar su padrón. Si Eventos
importara `com.passly.usuarios`, el build falla.

`ServicioDeVentas` concentra la mayor cantidad de dependencias salientes: es el
componente más complejo y el que más cuidado requiere para no volverse un punto
de acoplamiento excesivo.

**Por qué Productoras es un componente y no una tabla de Usuarios** (pregunta
probable en el oral): Usuarios custodia identidad y credenciales de personas;
Productora es identidad **comercial**, con ciclo de vida propio, nombre de
fantasía, CUIT y un padrón N:M. Sus consumidores futuros — Ventas, reportes,
facturación — no tienen nada que ver con el login. Meterla en Usuarios lo
volvería un god-module y le haría perder la raíz del grafo.

**Por qué Tickets y Accesos están separados** (pregunta probable en el oral):
operan sobre la misma entidad pero tienen responsabilidades distintas. Tickets es
propietario del ticket y su estado; Accesos resuelve el acto de validación en
puerta. La separación permite además que Accesos se suscriba al tópico para
precargar la información de validación, lo que no tendría sentido si fueran uno.

### 4.7 Estado: stateful vs stateless

**`ServicioDeVentas` es el stateful — implementado (PAS-8).** Durante la compra, el
carrito (`CarritoDeCompra`, `internal/negocio/`) vive en memoria mientras dura la
selección: crece llamada a llamada (agregar la misma línea dos veces suma cantidad,
no duplica), y expira a los 5 minutos desde que se creó. Es un
`@Component @SessionScope` — una instancia por sesión HTTP, administrada por el
contenedor — con **callbacks de ciclo de vida** (`@PostConstruct`, `@PreDestroy`)
logueados, que son la evidencia en vivo de que Spring decide cuándo nace y cuándo
muere, no el código de negocio.

**Todo lo demás es stateless.** Singletons de Spring, sin memoria del cliente
entre llamadas.

**Distinción crítica para la defensa:** *persistir datos no vuelve stateful a un
componente*. El estado relevante es el **conversacional en memoria**, no el del
negocio en disco. `ServicioDeFacturacion` puede guardar mil facturas y sigue
siendo stateless.

**Trade-off declarado por escrito:** el carrito podría persistirse en base o en
caché y volver el componente stateless — de hecho es lo que se hace en producción
para escalar. Se eligió la variante stateful deliberadamente para demostrar la
gestión de ciclo de vida por contenedor, contenido central de la Unidad II.
Reconocer el trade-off suma más que esconderlo.

**Dos relojes distintos, no uno redundante.** `expiraEn` es la regla de *negocio*:
absoluta desde que se creó el carrito, la valida el propio carrito en cada
operación de confirmar. El `server.servlet.session.timeout` de `application.yml`
(fijado en 5 min) es la limpieza del *contenedor*: decide cuándo Tomcat destruye la
sesión — y con ella, esta instancia —, no cuándo el negocio considera vencida la
oferta. Por eso el log de `@PreDestroy` por vencimiento puede aparecer bastante
después de que `expiraEn` ya pasó: el reaper de sesiones de Tomcat no corre al
segundo. `DELETE /api/ventas/carrito` invalida la sesión explícitamente para poder
mostrar el `@PreDestroy` en el acto durante la demo.

**La tensión con `SessionCreationPolicy.STATELESS` (PAS-6), y por qué no es una
contradicción.** Esa política solo le dice a *Spring Security* que no cree ni lea
`HttpSession` para guardar el `SecurityContext`: cada request se re-autentica con su
propio header `Authorization: Bearer` (JWT desde PAS-33; antes, Basic). No le dice nada al *servlet container*, que sigue creando una
sesión en cuanto algo la pide — y eso es exactamente lo que hace el proxy de un bean
`@SessionScope`. La autenticación sigue siendo stateless; el carrito, no.

**Consecuencia real, no cosmética, y la mitigación.** Con nada que asocie el
`JSESSIONID` al principal autenticado, alguien que reutilizara la cookie de sesión
de otro junto con su propio token vería el carrito ajeno. El carrito
guarda el id del comprador en su primera operación y lo valida en cada llamada
siguiente (`CarritoDeOtroCompradorException` → 409) en vez de confiar en la sesión
a secas — barato, y convierte un riesgo real en una decisión explicada.

**Detalle no obvio para el oral, descubierto probando el flujo en vivo:** Spring
Security cambia el `JSESSIONID` en **cada** request autenticado
(`ChangeSessionIdAuthenticationStrategy`, protección contra *session fixation* —
corre incluso bajo `STATELESS`, porque solo mira si ya existe una sesión, no la
política de creación; **verificado en vivo que sigue pasando con JWT**, PAS-33). El dato del carrito persiste porque el contenedor migra los
atributos de la sesión al nuevo id, pero la cookie de la respuesta anterior deja de
servir de inmediato. Un navegador real no lo nota (reenvía siempre la cookie más
reciente); probar el flujo a mano con `curl` sin encadenar `-b`/`-c` en *cada*
llamada lo hace ver como si el carrito se vaciara solo — no es un bug, es esta
rotación (ver `docs/http/README.md`).

### 4.8 Persistencia

**Una sola base física en Supabase, un esquema de Postgres por componente.**

```
passly (base)
├── usuarios.usuario
├── productoras.productora, productoras.miembro
├── eventos.evento, eventos.tipo_entrada
├── ventas.orden, ventas.item_orden
├── tickets.ticket
├── accesos.validacion
├── facturacion.factura
└── ...
```

En JPA: `@Table(name = "evento", schema = "eventos")`.

**Referencias entre esquemas: por id, sin clave foránea.** `eventos.evento.productora_id`
y `productoras.miembro.usuario_id` apuntan a tablas de otro componente y **no llevan FK
física**, porque una FK entre esquemas sería exactamente el join que esta sección prohíbe
y ataría los dos componentes a nivel de motor. La integridad la impone el negocio: antes
de crear un evento, Eventos le pregunta a `ProductoraService` si quien opera puede
gestionar esa productora — y esa pregunta da `false` para una productora inexistente, así
que no hay forma de crear un evento colgado de la nada. La contracara honesta es que un
borrado de productora podría dejar huérfanos; hoy ese borrado no existe, y queda declarado
como deuda (§10).

**Por qué no una base por componente:** eliminaría las transacciones ACID locales
entre componentes y obligaría a sagas con compensación. Como el sistema se
despliega en una unidad única, sería asumir el costo completo de una arquitectura
distribuida sin ninguno de sus beneficios — el antipatrón **monolito distribuido**.
Está escrito: [ADR-002](docs/adr/).

**En desarrollo se corre contra Postgres local en Docker, no contra Supabase directo**
(`docker-compose.yml`; `db/init/` crea los esquemas vacíos y Flyway las tablas, PAS-48). El componente no sabe contra qué
Postgres corre: la URL, el usuario y la contraseña salen de variables de entorno
(`PASSLY_DB_URL` / `PASSLY_DB_USER` / `PASSLY_DB_PASSWORD`, ver `.env.example`), con un default
que apunta al contenedor local. Pasar a Supabase es cambiar esas tres variables, nada de código.
Se eligió así para no depender de red durante el desarrollo diario y para no tener credenciales
reales dando vueltas; sigue valiendo el puerto 5432, nunca el 6543.

### 4.9 Patrones de diseño (mínimo: 3 distintos, justificados)

| Patrón | Dónde | Qué problema resuelve |
|---|---|---|
| **Facade** — [ADR-003](docs/adr/ADR-003-facade-servicio-de-ventas.md) | `ServicioDeVentas` (`VentaService` / `VentaServiceImpl` + `ConfirmacionDeCompra`) | Esconde la orquestación de inventario, pago, emisión y facturación tras una sola operación de compra |
| **Adapter / Port** — [ADR-004](docs/adr/ADR-004-adapter-y-port-proveedores-externos.md) | `PasarelaDePago` → `PasarelaDePagoReal` → `PagoService` (REST); `ClienteAfip` en `ServicioDeFacturacion` (SOAP pendiente) | Interfaz común de "proveedor externo" sobre dos protocolos incompatibles |
| **DAO** — [ADR-005](docs/adr/ADR-005-dao-repository-spring-data.md) | Capa `internal/datos` de todos los componentes (11 repositorios Spring Data JPA) | Desacopla la lógica del mecanismo de persistencia |
| **State** *(PAS-35)* — [ADR-006](docs/adr/ADR-006-state-ciclo-de-vida-del-evento.md) | `eventos/internal/datos/`: interfaz `EstadoDeEvento` + `Borrador`, `Publicado`, `Cancelado`; `Evento` delega en el estado actual | Las reglas de "qué admite cada estado" (publicar, cancelar, las cuatro ediciones de PAS-19, `admiteVentas()`) estaban en `if` repartidos por la entidad. Ahora cada estado es una clase que implementa lo que admite y lanza la excepción de **409** para lo que no. La columna sigue siendo el enum STRING; el objeto de estado se resuelve desde él (`EstadoDeEvento.de`) |
| **Componente stateful** — [ADR-007](docs/adr/ADR-007-componente-stateful-carrito-session-scope.md) | `CarritoDeCompra` (`@SessionScope`) | No es un patrón GoF sino una decisión de diseño que la consigna pide justificar: ciclo de vida por contenedor, dos relojes, chequeo de dueño (§4.7) |
| **Observer + canales** — [ADR-008](docs/adr/ADR-008-observer-pubsub-orden-pagada.md) | `OrdenPagada` → outbox ([ADR-011](docs/adr/ADR-011-outbox-transaccional.md)) → cola `orden.pagada` → `OrdenPagadaListener`; tópico `ticket.emitido` → Accesos y Notificaciones | Facturar sin frenar ni deshacer la venta, y sin arista Ventas → Facturación (PAS-32) |
| **Pure Fabrication** (GRASP) — [ADR-009](docs/adr/ADR-009-grasp-pure-fabrication-confirmacion-de-compra.md) | `ConfirmacionDeCompra` | Límite transaccional en un bean aparte, para que el cobro quede afuera de la transacción (§4.11) |
| **Transactional Outbox** — [ADR-011](docs/adr/ADR-011-outbox-transaccional.md) | `Outbox`, `DespachadorDeEventos` | Con el broker apagado no se pierden mensajes (PAS-51) |
| **Timeout, Retry, Circuit Breaker** — [ADR-012](docs/adr/ADR-012-resiliencia-resilience4j.md) | `ResilienciaDePasarela`, `ClienteAfipSoap` | Un externo lento o caído no cuelga al sistema (PAS-52) |
| **Strategy** *(reserva)* | Política de precios | Early-bird, general, cortesía, dinámico — intercambiables |
| **Factory** *(reserva)* | Creación de tickets/facturas | Según tipo de entrada |

> "Reserva" = candidatos extra por si se descarta alguno. De cada patrón hay que
> saber **qué problema resuelve** y **por qué se descartaron las alternativas**.
>
> **Un ADR por patrón (PAS-36):** ADR-003 a ADR-007, con índice en
> [`docs/adr/README.md`](docs/adr/README.md). Cada uno apunta a las clases reales y dice por qué
> se descartaron las alternativas.
>
> **Clase 12:** ADR-008 (Observer) y ADR-009 (Pure Fabrication) completan las cuatro categorías
> pedidas (GoF de comportamiento, GoF estructural, integración y GRASP). El mapeo a la consigna,
> el diagrama de estados y la auditoría SOLID están en [`docs/patrones.md`](docs/patrones.md); el
> esqueleto documental (BRD, HU con Gherkin, manual por rol, trazabilidad) en
> [`docs/esqueleto-documental.md`](docs/esqueleto-documental.md).

### 4.10 Integraciones

- **SOAP con WSDL (legado):** AFIP. Mockear el endpoint en vez de pelear con
  certificados de homologación.
- **REST (partner moderno):** pasarela de pago. Más la API REST propia que
  consumen la app web y la app móvil.
- **Cola punto a punto:** `orden.pagada` → Facturación. Un solo consumidor,
  porque una orden no puede facturarse dos veces. **Esa es la justificación de
  por qué es cola y no tópico.**
- **Tópico pub/sub:** `ticket.emitido` → Notificaciones + Accesos + métricas del
  organizador. Varios suscriptores independientes. **Esa es la justificación de
  por qué es tópico y no cola.**

> **Detalle completo en [`docs/integraciones.md`](docs/integraciones.md)** (PAS-27): inventario de
> todas las integraciones con canal, sync/async, estado real y justificación; el diagrama SOA
> (`docs/diagramas/integracion-soa.mmd`); y qué pasa si cae cada externo. Esa tabla es la fuente
> del estado de cada integración — al mergear el tópico o el SOAP, se actualiza allá.

### 4.11 Seguridad y transacciones

- **Roles:** `COMPRADOR`, `ORGANIZADOR`, `VALIDADOR`, `ADMIN`.
- **Autenticación: JWT (PAS-33; hasta la O1 fue HTTP Basic, PAS-6).** Sesión **STATELESS**,
  CSRF off (API REST). `POST /api/auth/login` (`seguridad/internal/AutenticacionController`)
  canjea email + contraseña por un **JWT HS256** (emisor `passly`, 2 h, `PASSLY_JWT_SECRET` de
  ≥ 32 bytes). Todo lo demás viaja con `Authorization: Bearer`, y el *resource server* de Spring
  Security valida firma, algoritmo (solo HS256: `alg: none` u otro → 401), emisor y vencimiento
  antes de que el request llegue a un controller. Para verificar la contraseña, `seguridad` usa
  el contrato `usuarios :: autenticacion` (`CredencialDTO`, que lleva el hash) y **el mismo
  `@Bean PasswordEncoder` de `usuarios`** (inyectado por tipo, sin un segundo bean). Si el email
  no existe, compara igual contra un hash de relleno: mismo mensaje y mismo tiempo de respuesta
  que una clave incorrecta (nada de enumeración de usuarios).
  - *Por qué se cambió:* en la O1 se eligió Basic porque JWT era complejidad sin beneficio. La
    consigna del 16/11 exige JWT, y además deja de viajar la contraseña en cada request (con Basic
    el frontend la guardaba en `sessionStorage` para armar el header; desde PAS-34 guarda solo el
    token).
  - *Por qué HS256 y no RS256:* el mismo proceso firma y valida. Un par de claves solo se
    justifica si un tercero tiene que verificar tokens sin poder emitirlos.
- **El `sub` del token es el id numérico, no el email.** `ConvertidorDeJwtAAutenticacion` arma
  la `Authentication` con ese id como nombre, así que `Authentication#getName()` sigue
  devolviendo el id, igual que con Basic, donde el `UserDetails` lo llevaba como username.
  Cualquier controller obtiene el id de quien opera con un tipo de Spring Security, sin depender
  de `usuarios` para resolver email → id. No es un detalle menor: `eventos` tiene declarado en su
  `package-info` que **no puede depender de `usuarios`** (§4.6), así que la resolución tiene que
  pasar por acá, una sola vez, dentro de `seguridad` (que sí depende de `usuarios`
  legítimamente). Pasar a JWT **no cambió ningún controller**. `GET /api/usuarios/me` (PAS-15)
  sigue siendo el "quién soy" con un token ya emitido.
- **El rol se lee vigente de Usuarios en cada request, no del claim `rol` del token** (decisión
  para el oral). El rol global cambia durante la sesión: crear una productora habilita
  `ORGANIZADOR` y aceptar una invitación puede habilitar `ORGANIZADOR` o `VALIDADOR`. Si la
  authority saliera del token, quien acaba de crear su productora seguiría como `COMPRADOR` hasta
  volver a iniciar sesión, y crear su primer evento le daría 403. El token prueba **quién es**;
  **qué puede hacer** se consulta en la fuente de verdad (una lectura por id, sin el BCrypt que
  Basic corría en cada request). Además, si la cuenta deja de existir, su token deja de servir.
  Cubierto por `AutenticacionJwtTest.elRolSeLeeActualizadoAunqueElTokenSeaAnterior`.
- **Un token inválido da 401 incluso en una ruta pública** (la cartelera): el filtro de Bearer
  valida todo token que recibe. Un token adulterado no se ignora en silencio. Por eso el
  frontend (PAS-34) manda el login **sin** token, y ante un 401 con token borra la sesión y lleva
  al login: un token viejo en `sessionStorage` no puede dejar a nadie afuera.

**Los dos ejes de la autorización** (implementado). Rol y alcance responden preguntas
distintas y por eso son dos enums, no uno:

| | Pregunta | Dónde vive |
|---|---|---|
| `Rol` | *¿qué tipo de cosas puede hacer?* | `usuarios.usuario.rol` (uno solo por cuenta) |
| `RolEnProductora` | *¿sobre las fiestas de quién?* | `productoras.miembro.rol_interno` — `DUENIO` / `STAFF` / `VALIDADOR` |

Colapsarlos daría o un rol global por productora — perdiendo el sentido del rol — o un
único rol global, y entonces cualquier validador podría escanear los tickets de cualquier
productora.

La invariante: **los dos ejes se cruzan una sola vez, al incorporar al miembro** (`DUENIO`
y `STAFF` exigen `ORGANIZADOR`; `VALIDADOR` exige `VALIDADOR`). Después ninguna operación
vuelve a consultar el rol global: se pregunta por la membresía. La verificación cara se
paga en el alta, no en cada request. Esta invariante es la que hace posible el
`@PreAuthorize("hasRole('ORGANIZADOR')")` de más abajo sin excluir a nadie legítimo: todo
`DUENIO`/`STAFF` de una productora ya tiene el rol global `ORGANIZADOR`.

**`COMPRADOR` es implícito:** cualquier usuario autenticado puede comprar, y el rol solo
agrega capacidades por encima. Resuelve que un ORGANIZADOR también pueda comprar entradas
sin abrir una segunda cuenta. El costo declarado es que `COMPRADOR` queda casi decorativo;
la alternativa evaluada fue `@ElementCollection Set<Rol>`, descartada por no justificar el
cambio de contrato de `UsuarioDTO` en esta entrega.

- **Autorización por rol declarativa con `@PreAuthorize`, en los controllers.** Grano grueso
  (anónimo vs autenticado) en el `SecurityFilterChain`; el rol, en `@PreAuthorize` sobre cada
  operación sensible. Se puso en el controller y no en el servicio para no acoplar
  `eventos`/`usuarios` a Spring Security y para no romper los seeders de demo, que llaman al
  servicio directo al arrancar (un `@PreAuthorize` sobre el servicio los haría fallar con
  AccessDenied en el boot). **Implementado (2 ops + bonus):**
  1. **Eventos:** solo `ORGANIZADOR` crea (`POST /api/eventos`) y publica
     (`POST /api/eventos/{id}/publicacion`) — **y, por debajo, solo si además puede gestionar
     la productora dueña del evento** (`ProductoraService.puedeGestionarEventos`, PAS-13): el rol
     es el filtro grueso en el controller, la membresía es el filtro fino en el servicio. Los
     cuatro endpoints de edición de PAS-19 (`PUT /api/eventos/{id}`,
     `POST/PUT /api/eventos/{id}/tipos-entrada[/{idTipo}]`,
     `POST /api/eventos/{id}/tipos-entrada/{idTipo}/ampliacion-de-cupo`) llevan el mismo
     `@PreAuthorize("hasRole('ORGANIZADOR')")` + `exigirGestionSobre` en el servicio — ninguna
     regla de autorización nueva, solo más operaciones detrás de la ya existente.
  2. **Usuarios:** el alta pública (`POST /api/usuarios`) solo crea `COMPRADOR`;
     `ORGANIZADOR`/`VALIDADOR`/`ADMIN` los da de alta un `ADMIN` autenticado
     (`#solicitud.rol == COMPRADOR or hasRole('ADMIN')`). Cierra el pendiente de PAS-5: el
     rol viajaba libre en `CrearUsuarioRequest`.
  3. **Bonus:** `GET /api/usuarios` (listar) solo `ADMIN`.
- **Códigos de una denegación (comportamiento por defecto de Spring Security):** ante un
  `@PreAuthorize` que deniega, el status depende de si hay identidad. Principal **anónimo →
  401** (Spring invoca el `AuthenticationEntryPoint`: "identificate"); principal **autenticado
  sin el rol → 403**. Por eso, en el endpoint público `POST /api/usuarios`, un anónimo que pide
  un rol privilegiado recibe **401**, no 403 (el 403 aparece cuando ya está autenticado, p.ej.
  un `COMPRADOR` intentando crear un evento). Útil para el oral: *anon+deny = 401, auth+deny = 403*.
- **Autorización por dueño, no por rol — implementado (PAS-8), el tercer patrón de
  `@PreAuthorize` del sistema.** `COMPRADOR` es implícito (más arriba): cualquier
  autenticado compra, así que ningún endpoint de `ventas` necesita filtrar por rol en
  el `POST` de confirmar o de agregar al carrito — eso ya lo cubre
  `anyRequest().authenticated()`. Lo que sí exige autorización explícita es que un
  comprador solo vea *sus propias* órdenes:
  - `GET /api/ventas/ordenes/{id}` filtra por dueño **en el servicio**
    (`OrdenRepository.findByIdAndCompradorId`) y devuelve **404, no 403**, si la orden
    no es de quien pregunta. Contraste con `ProductoraNoGestionableException` (403):
    una productora es pública, en una cartelera; una orden ajena no debería siquiera
    confirmar que existe.
  - `GET /api/ventas/compradores/{idComprador}/ordenes` sí lleva `@PreAuthorize`, pero
    distinto de los dos que ya existían (puro rol en Eventos/Usuarios, rol + membresía
    en Eventos vs. Productoras): acá es **rol *o* identidad propia** —
    `hasRole('ADMIN') or #idComprador.equals(...authentication.name...)` — sin que el
    servicio conozca Spring Security.
- **Borrador ajeno → 404, no 403 — implementado (PAS-25).** `GET /api/eventos/{id}` sigue
  siendo `permitAll` (es el link compartible), pero un evento en `BORRADOR` solo se devuelve
  si quien pregunta puede gestionar la productora dueña (`ProductoraService.puedeGestionarEventos`,
  la misma regla que `exigirGestionSobre`, sin regla nueva). Para el anónimo, el comprador y el
  organizador de **otra** productora, el borrador responde **404**, igual que un id que no
  existe: mismo criterio que las órdenes ajenas — un borrador es una fiesta no anunciada y un
  403 ya confirmaría que está en preparación. El contrato lo separa en
  `consultarEventoPublico(id)` y `consultarEvento(id, idUsuarioActuante)`; el controller trata
  como anónimo tanto `Authentication == null` como un `AnonymousAuthenticationToken` (cuyo
  `getName()` es `"anonymousUser"` y rompería el parseo del id). `CANCELADO` **no** se oculta:
  ya fue público y puede tener órdenes (ver §9, PAS-25).
- **Validacion en puerta implementada (PAS-31):** Accesos exige `@PreAuthorize` para
  VALIDADOR/ORGANIZADOR y `puedeValidarEntradas` para la membresia de la productora del
  evento. Tickets custodia el cambio atomico a USADO y Accesos audita el intento.

> **Estado:** Eventos, Productoras y Ventas resuelven "quién opera" con la identidad de
> Spring Security (`Authentication#getName()`, ver arriba). Ningún endpoint del backend
> depende de un header falsificable.
- **Transacción declarativa — implementada (PAS-8).** `ConfirmacionDeCompra.confirmar`
  (`internal/negocio/` de `ventas`) es el límite transaccional real de confirmar
  compra: descuento de cupo (`EventoService.descontarCupo`, que se **une** a esta
  misma transacción por propagación `REQUIRED` — un solo commit para el `UPDATE` de
  `eventos.tipo_entrada` y los `INSERT` de `ventas.orden`/`ventas.item_orden`, en dos
  esquemas de la misma base física) → registro de la orden. Si un paso falla, se
  revierte todo. **El cobro queda afuera** de esa transacción (igual que la
  facturación en §2: un externo lento no puede mantener una fila bloqueada, y no es
  rollbackeable) — y por eso vive en `VentaServiceImpl`, que **no lleva
  `@Transactional` de clase**: si lo llevara, Spring abriría la transacción antes de
  que el código llegue a cobrar. El límite transaccional tiene que ser un salto entre
  beans (llamar a `this.metodo()` desde el mismo objeto no pasa por el proxy de
  Spring, y `@Transactional` no se aplicaría) — el motivo exacto está en el Javadoc de
  `ConfirmacionDeCompra`. Si la confirmación falla después de cobrar, se compensa
  (`PasarelaDePago.revertir`) y se relanza; el carrito no se vacía, para poder
  reintentar sin perder la selección.

---

## 5. Checklist §6 — la vara de evaluación

Estado al 30/11 sobre `develop`. Los requisitos nuevos de la consigna del profe (JWT, State, ADR
por patrón, resiliencia, IA, testing, G1 a G9) están en
[`docs/plan-entregas.md`](docs/plan-entregas.md).

- [x] 6+ componentes de negocio, cada uno con interfaz explícita y documentada (10)
- [x] 1 stateful + 1 stateless, ambos justificados por escrito (§4.7)
- [x] Arquitectura en capas explícita en cada componente (`web`/`negocio`/`datos`)
- [x] 3+ patrones de diseño distintos, aplicados y justificados (Facade, Adapter/Port, DAO,
  State — PAS-35), cada uno con su ADR (ADR-003 a ADR-014)
- [x] 1 integración SOAP con WSDL (legado) → AFIP, con Fault y XXE (PAS-50)
- [x] 1 integración REST (partner moderno) → pasarela de pago (PAS-7, PAS-29)
- [x] 2 procesos async: cola P2P `orden.pagada` (PAS-32) y tópico `ticket.emitido` (PAS-51)
- [x] Seguridad declarativa (auth + rol) en 2+ operaciones sensibles, con **JWT** (PAS-33 backend, PAS-34 web)
- [x] Transacciones declarativas en 1 flujo crítico multipaso (`ConfirmacionDeCompra`)
- [x] Stack consistente y justificado (Spring Boot)
- [x] Repo Git con historial incremental, no un volcado final

### Puntos extra (§7)

- [x] Resiliencia: si un externo cae, el resto sigue funcionando (Resilience4j, outbox, DLQ; PAS-51/52).
  **Pasó a ser obligatorio para el 30/11:** timeout de 5 s con fallback, DLQ, sin pérdida de
  mensajes con el broker apagado
- [x] Heterogeneidad: el `ia-gateway` en Node se integra por HTTP (PAS-57)
- [ ] Escalabilidad: escalar un componente bajo carga y medir la mejora. No se escaló, pero sí se
  midió: k6 con 50 usuarios da **p95 14 ms** en local (PAS-64)
- [x] **2 ADR** de arquitectura: (a) monolito modular vs. microservicios, (b) esquema por
  componente vs. base por componente

---

## 6. Cronograma

**Regla del §4 del anexo:** cada entrega suma funcionalidad real y verificable
sobre la anterior. No se puede mostrar menos que en la entrega previa.

| # | Fecha | Carácter | Qué se entrega |
|---|---|---|---|
| Checkpoint 1 | **31/08** ✅ | Formativo, no obligatorio | 6+ componentes con interfaces + diagrama + stack justificado + **1 componente desplegado y corriendo** + doc 2-4 pág |
| Obligatoria 1 | **14/09** ✅ | Obligatoria, defensa oral | 3+ componentes andando + 1 stateful/1 stateless + 3 patrones + seguridad por rol + doc 5-8 pág |
| Checkpoint 2 | **19/10** ✅ | Formativo, no obligatorio | Diagrama SOA + 1 proceso async real + doc funcional + manual de usuario + **prototipo Figma** |
| **2.ª Entrega Parcial** | **16/11** | Obligatoria, en vivo | Núcleo funcionando: capas, flujo punta a punta, patrones con ADR, **State con 409**, **JWT** + rol, mensajería, primeros tests unitarios, Jira al día, feedback del diseño |
| **Entrega final** | **30/11** | Única y última entrega: integración completa + testing. G1-G9 eliminatorias + ejes A-E (mín. 4 en cada uno), tag `v1.0-final` (y `v1.0-testing`) | SOAP (Fault + XXE), REST, mensajería, resiliencia, Idempotency-Key + ETag, Problem Details, **IA vía gateway**, QA designado, CI con cobertura, plan de pruebas, trazabilidad, defectos, manual, ensayo G1-G9 |
| Recuperatorio | a confirmar | — | Correcciones marcadas: qué se corrigió y dónde |

**Esta tabla reemplaza a la anterior** (que tenía la Obligatoria 2 el 09/11 y el final el 21/12
o el 30/11). Viene del mensaje del profe recibido en noviembre. El detalle de cada entrega, con
el estado de cada requisito, está en [`docs/plan-entregas.md`](docs/plan-entregas.md).

---

## 7. Convenciones de trabajo

- **Git:** commits incrementales y frecuentes, con participación visible de
  **todos** los integrantes. Nada de un único commit final.
- **Jira / Trello / Azure DevOps:** tablero al día **en todo momento**, no la
  víspera. Acceso de lectura al docente desde la primera entrega; puede pedirlo
  sin aviso. **El equipo usa Linear** (`linear.app/passly`, equipo `PAS`) y **la cátedra lo
  aceptó** en lugar de Jira (G5). Cada defecto es un issue `Bug` con severidad y `HU-XX`.
  La [matriz de trazabilidad](docs/trazabilidad.md) vincula las historias con el tablero operativo.
- **Documentación = subproducto del trabajo.** Los `.md` de `docs/` se escriben a
  medida que se decide, y en cada entrega se exportan a PDF. Es el 15% de la
  rúbrica, obtenido sin trabajo extra.
- **Declarar uso de IA** en cada entrega obligatoria: qué se usó y para qué. Cada
  integrante debe poder defender cualquier parte igual.
- **App web:** responsive obligatorio.
- **App móvil:** adaptarse a distintos tamaños de pantalla y a la orientación.
- Prototipo navegable en Figma para el 19/10.

---

## 8. Estructura del repo

```
passly/
├── CLAUDE.md              ← este archivo
├── CLAUDE.local.md        ← rutas y entorno personales (gitignored)
├── README.md              ← qué es Passly y cómo levantarlo
├── docker-compose.yml     ← Postgres y Artemis local de desarrollo (PAS-32)
├── db/init/               ← scripts de inicialización del contenedor (CREATE SCHEMA por componente)
├── .env.example           ← plantilla de variables de entorno, sin secretos
├── docs/
│   ├── ddl-eventos.sql    ← DDL de referencia del esquema eventos (Hibernate lo genera)
│   ├── ddl-productoras.sql ← ídem esquema productoras (incl. por qué miembro.usuario_id no lleva FK)
│   ├── ddl-pagos.sql      ← ídem esquema pagos (incl. por qué no guarda datos de tarjeta)
│   ├── ddl-ventas.sql     ← ídem esquema ventas
│   ├── http/              ← peticiones .http (REST Client) + README:
│   │                        salud, cartelera con filtro, flujo feliz (incl. republicar → 409),
│   │                        errores (401/403/404/409), productoras, y **aislamiento entre
│   │                        productoras** — el guion central de la demo
│   ├── plan-entregas.md   ← QUÉ FALTA: requisitos del 16/11 y del 30/11 (entrega final) con estado e issue
│   ├── adr/               ← README (índice), ADR-001/002 (arquitectura) y ADR-003 a 007 (patrones, PAS-36)
│   ├── mensajeria.md, accesos.md, invitaciones-y-compra-invitada.md, correcciones-ux-flujos.md
│   ├── integraciones.md   ← inventario SOA: cada integración, canal, sync/async, estado (PAS-27)
│   ├── funcional.md       ← historias de usuario con estado real + diagrama de casos de uso (PAS-28)
│   ├── manual-de-usuario.md ← manual por rol, sin jerga, con capturas de la app real (PAS-28)
│   ├── manual/img/        ← capturas del manual (perfil demo, base limpia)
│   ├── diagramas/         ← integracion-soa.mmd (fuente Mermaid) + .png/.svg exportados
│   ├── entrega-c2/        ← PDF del Checkpoint 2 + pdf.css + README con el comando para regenerarlo
│   ├── entrega-final/     ← ENTREGA FINAL: Passly_Informe_Final_Grupo2.pdf, Passly_Manual_de_Usuario_Grupo2.pdf,
│   │                        testing.md, declaracion-ia.md. latex/: fuentes .tex, diagramas PlantUML, capturas,
│   │                        Dockerfile y compilar.sh (regenera todo con Docker)
│   └── modulith/          ← salida de Documenter (PAS-9): components.puml (diagrama global),
│                            un module-*.puml/.adoc por módulo, y el README que explica cómo
│                            regenerarlos y la corrida real de "romper una regla a propósito"
├── .github/workflows/     ← ci.yml (PAS-38): suite completa `./mvnw verify` contra Postgres
│                            (service container, esquemas de db/init/), reporte JaCoCo de la capa
│                            de negocio como artefacto, y lint + build del frontend.
│                            modulith-boundaries.yml: chequeo rapido de fronteras, sin base
├── backend/               ← Spring Boot, un paquete por componente
│   ├── pom.xml
│   ├── mvnw, mvnw.cmd, .mvn/  ← Maven wrapper
│   └── src/
│       ├── main/java/com/passly/     ← código (§4.3)
│       ├── main/resources/application.yml
│       └── test/java/com/passly/     ← integracion (@SpringBootTest contra Postgres) y unitarios
│                                        puros en */internal/negocio (JUnit 5 + Mockito, PAS-38)
├── frontend/              ← app web (comprador + organizador), Vite + React + TS (PAS-14)
│   ├── package.json, tsconfig*.json, vite.config.ts
│   ├── .env.example       ← VITE_API_BASE_URL, plantilla sin secretos
│   └── src/
│       ├── router.tsx, App.tsx, theme.css
│       ├── layout/        ← AppLayout, Header, RutaPrivada, EstadoCarga/EstadoError
│       ├── lib/http/       ← httpClient (fetch + Bearer + credentials:'include' + ApiError)
│       ├── lib/auth/       ← session.ts (sessionStorage) + AuthContext
│       ├── usuarios/, ventas/   ← un paquete por componente del backend, cada uno con
│       │                    types.ts + api.ts + sus páginas
│       ├── eventos/       ← CarteleraPage (búsqueda + filtro ?productora=), DetalleEventoPage,
│       │                    alta/edición, EventosDeProductoraPage (backoffice) y
│       │                    TarjetaEvento — la tarjeta compartida con la página de productora (PAS-26)
│       └── productoras/   ← ProductorasPage, BackofficePage (padrón) y
│                            PaginaProductoraPage — página PÚBLICA /productoras/:id (PAS-26)
├── tests/carga/, tests/mediciones/ ← k6 y Lighthouse/axe (PAS-64); resultados en docs/evidencia/
├── tests/api/            ← colección de Postman + Newman (PAS-63), corre en el job `api` del CI
├── tests/contrato/       ← prueba de contrato SOAP: respuestas del mock de AFIP contra el WSDL (job `api`)
└── app-validador/         ← app móvil del validador, Expo SDK 58 (16/11). App.tsx + src/api.ts;
                             android/ se genera con `expo prebuild` y no se versiona (ver su README)
```

> Los archivos `docs/arquitectura.md`, `docs/componentes.md`, `docs/patrones.md` y
> `docs/entregas.md` que se habían previsto no se escribieron: el estado vive en
> `docs/plan-entregas.md` y los patrones, en los ADR (PAS-36).

> `CLAUDE.local.md` es un archivo personal opcional (gitignored); puede no existir
> en un clon recién hecho. Los `.md` de `docs/` listados como aspiracionales todavía
> no están escritos: hoy `docs/` contiene los DDL de referencia (`ddl-eventos.sql`,
> `ddl-productoras.sql`, `ddl-pagos.sql`, `ddl-ventas.sql`), `http/`, `modulith/` y `adr/`,
> más `integraciones.md`, `diagramas/` y `entrega-c2/` (PAS-27), y `funcional.md`,
> `manual-de-usuario.md` y `manual/img/` (PAS-28).

---

## 9. Estado actual

> **Corte al 14/11:** lo de abajo describe `main` hasta PAS-32 inclusive (último merge: 19/10).
> PAS-31 y PAS-32 están al final, en sus propias secciones. **Lo que falta está en
> [`docs/plan-entregas.md`](docs/plan-entregas.md)**; cada issue nuevo que se cierre agrega acá
> su párrafo (qué se hizo, qué decisión vale para el oral) y tacha su fila en ese plan.

**Entrega del 31/08 lista:** informe con arquitectura, 8 componentes con
interfaces, stack justificado y diagramas.

**`ServicioDeEventos` implementado y verificado end-to-end** (31/08): las tres capas
separadas, esquema `eventos` propio, Spring Modulith verificando fronteras y generando
documentación desde el código, datos de demo, y el flujo completo probado con curl —
incluido el 409 al intentar republicar un evento. Corre contra Postgres local en Docker; el
paso a Supabase es solo cambiar variables de entorno (§4.8).

**`ServicioDeUsuarios` implementado** (PAS-5): las tres capas separadas, esquema `usuarios`
propio, los roles del dominio (`COMPRADOR` / `ORGANIZADOR` / `VALIDADOR` / `ADMIN`) como parte
del contrato, y la credencial guardada **hasheada con BCrypt**. El `PasswordEncoder` es un
`@Bean` propio del componente (`spring-security-crypto` — solo la librería de hashing, sin
filter chain ni `@PreAuthorize`): **PAS-6 reutiliza ese mismo encoder para verificar el login**,
y el hash nunca sale del componente (el `UsuarioDTO` no lo incluye). El test de fronteras de
Modulith sigue en verde con el segundo módulo.

**`ServicioDeProductoras` implementado y Passly pasó a ser multi-productora** (PAS-13): las
tres capas separadas, esquema `productoras` propio con el padrón de miembros, y el evento
con dueño. Verificado end-to-end: la cartelera muestra fiestas de dos productoras distintas
y se puede filtrar por organizador; una productora recibe **403** al intentar publicar el
evento de otra, un `VALIDADOR` de la productora también (pertenecer ≠ poder gestionar), sin
identidad es **401**, y un `COMPRADOR` recibe **409** al intentar crear una productora.

Lo relevante para la defensa no es el CRUD sino el episodio de §4.4: al aparecer la
dependencia `eventos → productoras`, **el build falló** hasta declararla, y después falló el
test que afirmaba que Eventos era la raíz. Como efecto colateral, los datos de demo se
mudaron a `com.passly.demo`: sembrar un evento de Aurora exige actuar como alguien de
Aurora, y un seeder dentro de Eventos habría necesitado justamente la dependencia a Usuarios
que el diseño existe para evitar. Los datos de demo son un cliente del sistema, como la app
web, y usan solo contratos públicos.

**Seguridad implementada** (PAS-6): módulo **`seguridad/`** con Spring Security — **HTTP Basic**,
sesión **STATELESS**, autorización por rol declarativa con `@PreAuthorize` **en los controllers**
sobre 2 operaciones sensibles (Eventos: solo `ORGANIZADOR` crea/publica; Usuarios: el alta
pública solo crea `COMPRADOR`, el resto lo da de alta un `ADMIN`) más el bonus (listar usuarios
solo `ADMIN`). Autentica contra `usuarios` por el contrato `usuarios :: autenticacion`
(`CredencialDTO`) y **reutiliza el `PasswordEncoder`** del componente, sin crear un segundo bean.
Un test de integración (`AutorizacionPorRolTest`) fija que un `COMPRADOR` autenticado no puede
crear eventos. El test de fronteras de Modulith sigue verde con el cuarto módulo. Detalle en §4.11.

Integrar Seguridad con Productoras (ambas ramas partían del mismo `main`, previo a PAS-13) exigió
resolver algo más que el conflicto de texto en `EventoController`: el `@PreAuthorize` de PAS-6
estaba escrito sobre la firma vieja de `crearEvento`/`publicarEvento`, sin el `idUsuarioActuante`
que PAS-13 les agregó para verificar membresía. Se aprovechó el momento para migrar Eventos del
header temporal `X-Usuario-Id` a la identidad real de Spring Security — la migración que el propio
`CLAUDE.md` daba por "una línea por endpoint". No lo fue del todo: el `UserDetails` de PAS-6 solo
llevaba email y rol, sin el id numérico que Eventos necesita, y resolverlo llamando a
`UsuarioService` desde Eventos habría violado la dependencia declarada en su `package-info`
(`eventos → productoras`, nada de `usuarios`). La solución fue hacer que
`DetalleDeUsuarioParaAutenticacion` arme el `UserDetails` con el **id** como `username` en vez del
email: el login se sigue haciendo por email, pero `Authentication#getName()` después de
autenticar ya es el id, así que Eventos lo lee con un tipo de Spring Security, sin tocar Usuarios
(detalle completo en §4.11).

**Productoras migró a `Authentication`** (preparación de PAS-8): mismo patrón que Eventos,
`Authentication#getName()` en vez de `X-Usuario-Id`. No cambió ningún DTO ni ninguna firma de
`ProductoraService` — la identidad siempre viajó como parámetro aparte del *request body*. Se
hizo antes de `ServicioDeVentas` porque el propio CLAUDE.md ya lo pedía en §9, y porque un
componente nuevo que depende de identidad no debería construirse sobre un header falsificable
que está a un commit de desaparecer. El handler de `MissingRequestHeaderException` en
`ManejadorDeErroresDeProductoras` quedó sin uso y se eliminó.

**`ServicioDeVentas` implementado — el stateful y la transacción declarativa que cerraban
el checklist §6** (PAS-8): el componente con más dependencias salientes del sistema, y el
más complejo hasta ahora. Tres piezas nuevas de diseño, ninguna copiada mecánicamente de la
plantilla de `eventos`:

- **El carrito** (`CarritoDeCompra`, `@Component @SessionScope`) es el stateful. No reserva
  cupo — trade-off declarado, sobreventa optimista posible entre carritos simultáneos — y
  guarda quién es su dueño para blindarse del riesgo de sesión que trae `STATELESS`. Detalle
  completo, incluida la rotación de `JSESSIONID` en cada request que hay que saber explicar
  en el oral, en §4.7.
- **La transacción declarativa** vive en `ConfirmacionDeCompra`, un bean *aparte* de
  `VentaServiceImpl` — no por estilo, sino porque el cobro tiene que quedar afuera de la
  transacción (§2) y la auto-invocación rompe el proxy de `@Transactional` si ambas cosas
  compartieran clase. `EventoService.descontarCupo` se une a esa misma transacción por
  propagación `REQUIRED`: un solo commit para dos esquemas, el payoff concreto del ADR
  "monolito modular" (§4.2). Detalle en §4.11.
- **`PasarelaDePago` / `PasarelaDePagoSimulada`** es el tercer patrón de diseño del checklist
  (Port/Adapter, además de Facade y DAO), y resuelve sin bloquear el hecho de que
  `ServicioDePagos` (PAS-7) todavía no existe: el día que exista, se escribe un segundo
  adapter y `VentaServiceImpl` no se toca.

Se agregó también el contrato `EventoService.descontarCupo` (en lote, ordenado por id para
reducir la ventana de deadlock entre compras concurrentes) — el primer método de *escritura*
que `eventos` expone a otro componente, y el que pone a trabajar el `@Version` de
`TipoEntrada` que se había dejado preparado desde antes de que `ventas` existiera.

**Un bug real, encontrado probando en vivo y no en un test:** `consultarOrden` y
`listarOrdenesDeComprador` daban 500 (`LazyInitializationException` sobre `Orden.items`)
hasta agregarles `@Transactional(readOnly = true)` a nivel de método — sin contradecir el
"`VentaServiceImpl` sin `@Transactional` de clase", porque esa anotación puntual no envuelve
ningún cobro, solo una lectura. Quedó cubierto por `ConfirmarCompraTest` para que no vuelva.

Verificado end-to-end contra la app real (perfil demo): el carrito crece y funde cantidades
del mismo tipo de entrada, confirmar descuenta cupo real y cobra, y el rollback central — un
carrito de dos líneas donde la segunda excede el cupo — revierte también la primera línea
(que ya había hecho `flush`) y compensa el cobro, dejando el carrito intacto para reintentar.

**`ServicioDePagos` implementado en paralelo** (PAS-7, desarrollado en rama propia mientras
avanzaba PAS-8, recién integrado a `main`): Adapter REST hacia la pasarela de pago externa.
Las tres capas separadas, esquema `pagos` propio, y **sin dependencias salientes a ningún
otro componente de Passly** (`allowedDependencies = {}`) — su única colaboración es una
llamada HTTP a un proveedor externo, que no es una dependencia de módulo en el sentido de
Spring Modulith. El endpoint de la pasarela está mockeado con un `@RestController` propio
(`internal.pasarelamock`) que corre en el mismo proceso, con el mismo criterio que este
documento aplica a AFIP: no pelear con un proveedor real ni con certificados de
homologación. `PagoServiceImpl` le habla por `RestClient` real (HTTP de verdad, no una
llamada Java directa), así que pasar a un proveedor real es cambiar la propiedad
`passly.pagos.pasarela.base-url` — el mismo patrón de externalización que la URL de la base
de datos (§4.8). Distingue explícitamente el rechazo de negocio (`PagoRechazadoException` →
402, la pasarela respondió que no) de la caída técnica del proveedor
(`PasarelaDePagoNoDisponibleException` → 503, la pasarela no respondió), y la llamada HTTP
queda deliberadamente fuera de cualquier `@Transactional` — un externo lento no puede
sostener una fila de la base bloqueada (§2). No persiste número de tarjeta ni código de
seguridad: son datos transitorios que se descartan apenas se usan, el mismo criterio que
`usuarios` aplica a la contraseña hasheada. Al ser un componente sin dependencias, se pudo
desarrollar en paralelo sin bloquear ni ser bloqueado por Ventas.

**Pendiente en ese momento, resuelto en PAS-29 (ver más abajo):** `ventas` seguía cobrando con
`PasarelaDePagoSimulada`, no con el `ServicioDePagos` que este merge trajo — cablear
`VentaServiceImpl` a `PagoService` no fue un efecto automático de mergear ambas ramas.

**`frontend/` — esqueleto de la app web implementado** (PAS-14, en paralelo al backend): Vite +
React + TypeScript, con carpetas por módulo de negocio (`usuarios/`, `productoras/`,
`eventos/`, `ventas/`) reflejando los componentes del backend en vez de agrupar por tipo de
archivo — mismo criterio de "rebanada vertical" que el resto del sistema. Router
(`react-router-dom`) con rutas públicas (cartelera, detalle de evento, login, registro) y
privadas (carrito, mis órdenes, backoffice de productora) detrás de un guard que redirige a
`/login`. Sobre ese esqueleto ya se integraron **PAS-15** (identidad), **PAS-16** (alta y padrón
de productoras), **PAS-17** (cartelera y backoffice de eventos) y **PAS-18** (carrito, checkout
y mis órdenes) — ver más abajo. Ninguna ruta conserva placeholder.

El cliente HTTP (`lib/http/httpClient.ts`) centraliza tres cosas que, si no, cada módulo
reimplementaría: el header `Authorization: Bearer` con el JWT guardado en `sessionStorage`
(PAS-34; hasta entonces era un Basic armado con el password guardado — §4.11), y el cierre de
sesión ante un 401 con token; `credentials: 'include'` en
toda llamada (el carrito de `ventas` vive en una `HttpSession` aunque la autenticación sea
stateless — §4.7), y el parseo de `ProblemDetail` (RFC 9457, incluido el campo `errores` que
agregan los `@RestControllerAdvice` en validaciones 400) en una `ApiError` tipada por
`status`.

**Dos decisiones que valen para el oral:**

- **CORS no existía en el backend y se agregó en esta misma rama**
  (`seguridad/internal/ConfiguracionDeSeguridad.java`, bean `CorsConfigurationSource`,
  origen externalizado por `passly.web.origen` — mismo patrón que
  `passly.pagos.pasarela.base-url`, §9 arriba). No es una migración de arquitectura: es la
  contraparte obligatoria de exponer un API REST a un cliente que corre en otro origen
  (`localhost:5173` en desarrollo) y que además necesita mandar la cookie de sesión del
  carrito.
- **La deuda del "quién soy" tras un login real quedó declarada acá y la resolvió PAS-15.**
  PAS-14 dejó el `AuthContext` listo para guardar un `UsuarioDTO`, pero con HTTP Basic puro
  (email + password) el backend no tenía cómo devolverlo sin conocer el `id` de antemano.
  PAS-15 agregó `GET /api/usuarios/me` y montó el login sobre eso (detalle en el párrafo de
  PAS-15 más abajo). Sigue sin haber JWT ni sesión de auth propia: sólo un "quién soy" sobre
  el mismo Basic.

**`frontend/usuarios/` — pantallas de identidad implementadas (PAS-15):** registro, login,
perfil propio y logout, sobre el esqueleto de PAS-14. El **registro** (`POST /api/usuarios`)
siempre crea `COMPRADOR` —el formulario no ofrece elegir rol— y auto-inicia la sesión con el
`UsuarioDTO` que devuelve el alta. El **login** valida email + password contra
`GET /api/usuarios/me`: un **401** es "credenciales inválidas", distinto del **403** "no tenés
permiso" de las ops sensibles (§4.11). El **perfil** muestra los datos del autenticado y, sólo
si el rol es `ADMIN`, un alta de `ORGANIZADOR`/`VALIDADOR`/`ADMIN` (bonus, mismo
`POST /api/usuarios` con rol). Del lado del **backend**, la única adición es
`GET /api/usuarios/me` en `UsuarioController`: lee el id del principal
(`Authentication#getName()`, §4.11) y devuelve su `UsuarioDTO`; queda protegido por el filter
chain (no está en `permitAll` → anónimo = 401) y cierra la deuda del "quién soy" que PAS-14
había dejado declarada.

**`frontend/productoras/` — alta y padrón implementados (PAS-16):** el usuario autenticado lista
sus productoras, crea una nueva y accede al backoffice. El dueño puede consultar el padrón y
agregar miembros con rol interno; la autorización efectiva permanece en el backend y la UI
solo adapta las acciones visibles al rol recibido.

**`frontend/eventos/` — cartelera y backoffice implementados (PAS-17):** la cartelera y el
detalle son públicos; un organizador puede listar los eventos de su productora, crear borradores
y publicarlos. La UI reutiliza los contratos REST existentes y muestra disponibilidad y precios
sin duplicar reglas de negocio del backend.

**`frontend/ventas/` — flujo de compra implementado (PAS-18):** selección con stepper en el
detalle de evento, checkout (`/carrito`) con cuenta regresiva del carrito, compra confirmada /
detalle de orden (`/mis-ordenes/:id`) y mis órdenes con pestañas Próximas/Pasadas, sobre los
frames Web 02/03/04/06/12 del Figma. Los tokens de `theme.css` pasaron a ser los del Figma
(antes estaban relevados a ojo). Tres decisiones, cada una verificada en un navegador real y no
solo en el REST Client, que valen para el oral:

- **Cola serial de requests autenticados en `httpClient`.** Spring Security rota el `JSESSIONID`
  en cada request autenticado (§4.7; **con JWT también**, verificado en PAS-33, así que PAS-34 la
  mantuvo) y Tomcat descarta el id viejo en el acto: dos requests
  autenticados en paralelo con la misma cookie hacen que el segundo llegue con un id muerto, y si
  toca el carrito el contenedor le crea una sesión nueva, vacía. Encolados, cada uno sale con la
  cookie que dejó el anterior. **Límite honesto:** recargar la página (F5) con un request
  autenticado en vuelo pierde el carrito igual — el servidor ya rotó el id y la respuesta con la
  cookie nueva nunca llega. Reproducido 3/3; la navegación dentro de la SPA no lo sufre. Lo
  resolvería el backend dejando de rotar el id (`sessionFixation().none()`, que bajo `STATELESS` +
  el chequeo de dueño del carrito no abre ningún riesgo), decisión pendiente del equipo.
- **El reloj del carrito no se reinicia al vaciarlo.** `expiraEn` se fija al crear el bean
  `@SessionScope`: después de comprar, el siguiente carrito de la misma sesión nacería vencido.
  Por eso el front hace `DELETE /api/ventas/carrito` (invalida la sesión) al confirmar y antes de
  agregar a un carrito ya vencido.
- **Salir abandona el carrito antes de borrar las credenciales.** La cookie es http-only y
  sobrevive al logout; si otra persona entra en el mismo navegador, el backend le responde 409
  (`CarritoDeOtroCompradorException`) incluso en el `DELETE`, sin salida hasta que venza la
  sesión.

Lo que el Figma muestra y el backend todavía no tiene (datos de facturación, otros medios de
pago además de tarjeta, cargo por servicio, descarga de entradas, envío por mail) **no se
simuló**: la pantalla muestra lo real y dice qué componente lo va a traer. El pago con tarjeta
en sí **ya dejó de estar en esa lista**: desde PAS-29/PAS-30 el checkout cobra de verdad contra
`PagoService`. Mismo criterio con el copy "tus entradas están reservadas": el carrito no
reserva cupo (§4.7), así que dice "tu carrito vence en".

**`ServicioDeEventos` gana edición (PAS-19):** hasta acá un evento nacía y solo podía
publicarse — ni sus datos, ni sus tipos de entrada, ni el cupo eran editables después de
`crearEvento`. Cuatro operaciones nuevas en el contrato, todas con la misma autorización que
crear/publicar (rol `ORGANIZADOR` + membresía sobre la productora, §4.11), y la matriz que
decide qué se admite según el estado del evento:

| Edición | BORRADOR | PUBLICADO | CANCELADO |
|---|---|---|---|
| Datos del evento (`PUT /api/eventos/{id}`) | ✅ | ❌ 409 | ❌ 409 |
| Editar un tipo de entrada (`PUT .../tipos-entrada/{id}`) | ✅ (cupo nunca < vendidas) | ❌ 409 | ❌ 409 |
| Agregar un tipo de entrada (`POST .../tipos-entrada`) | ✅ | ✅ | ❌ 409 |
| Ampliar cupo (`POST .../tipos-entrada/{id}/ampliacion-de-cupo`) | ✅ | ✅ | ❌ 409 |

La regla que vale la pena defender en el oral: **publicado, solo se admite ampliar** — nada que
pueda perjudicar a quien ya compró o ya vio la cartelera (bajar un precio, sacar cupo, cambiar la
fecha). Por eso "sumar cupo" es una acción de negocio con endpoint propio
(`POST .../ampliacion-de-cupo`, mismo criterio que `POST .../publicacion`, §4.5) y no un caso más
del `PUT` del tipo de entrada, que solo vale en borrador. Las reglas viven en el agregado
(`Evento.editarDatos` / `sumarTipoEntrada` / `editarTipoEntrada` / `ampliarCupo`, y
`TipoEntrada.editar` / `ampliarCupo`), con una excepción nueva y propia
(`EdicionDeEventoInvalidaException` → 409) separada de `TransicionDeEstadoInvalidaException`
porque no hay ninguna transición de estado de por medio. **Eliminar un tipo de entrada quedó
fuera de alcance** (para "sacar" en borrador se baja el cupo); no eliminar tampoco fue elegido a
propósito, para no reabrir la duda de qué pasa con un tipo de entrada que ya tuvo ventas.

**Un bug real, encontrado probando el endpoint en el navegador y no en `EdicionDeEventoTest`:**
`agregarTipoEntrada` devolvía el tipo de entrada nuevo con `id: null` en la misma respuesta 201.
A diferencia de `crearEvento`, que llama `eventoRepository.save(evento)` y por eso el `INSERT` con
`GenerationType.IDENTITY` sale en el acto, acá `evento` ya es una entidad administrada: Hibernate
solo cascadea el alta del hijo nuevo al hacer `flush`, y sin uno explícito el DTO se arma antes de
que exista ese `flush` (la transacción recién confirma, y flushea, al volver del método). La
solución es la misma que ya usaba `descontarCupo` por el motivo espejado: un `eventoRepository.flush()`
después de `sumarTipoEntrada`. Quedó cubierto en el test (`vip.id()` no nulo) para que no vuelva.

**ServicioDeTickets implementado (PAS-20):** `ConfirmacionDeCompra` emite un ticket por unidad
después de persistir la orden y dentro de la misma transacción local. Cada ticket recibe un UUID,
un contenido firmado con HMAC-SHA256 y una imagen QR generada con ZXing. La app web los consulta
por orden, los muestra individualmente y permite descargar el PNG. El próximo paso es
`ServicioDeAccesos`, que reutilizará la verificación de firma para validar en la puerta.

**Link compartible (PAS-25):** el link de cada evento es su detalle público,
`/eventos/{id}`. Se cerraron tres huecos. (1) **Fuga de borradores:** `GET /api/eventos/{id}`
devolvía el evento en cualquier estado; ahora un `BORRADOR` solo lo ve quien gestiona la
productora dueña, y para el resto responde **404**. El contrato se separó en
`consultarEventoPublico(id)` (anónimo) y `consultarEvento(id, idUsuarioActuante)`
(autenticado); el controller decide cuál llamar y trata como anónimo tanto un `Authentication`
nulo como un `AnonymousAuthenticationToken`. Cubierto por `DetalleDeEventoTest` (anónimo,
token anónimo, organizador dueño, organizador de otra productora, publicado). (2) **Copiar
link:** el backoffice (`EventosDeProductoraPage`) tiene un botón por evento publicado; en los
borradores aparece deshabilitado. (3) **Volver después de registrarse:** `RegistroPage` respeta
`location.state.from` como `LoginPage`, y los links entre login y registro propagan ese
`state`. El flujo queda: link → "Ingresá para comprar" → login → "Crear una" → alta → **mismo
evento**. `DetalleEventoPage` muestra "no existe o todavía no está publicado" ante el 404.

*Para el oral, por qué 404 y no 403:* un 403 dice "existe, pero no es para vos", y eso ya
filtra información: que esa productora tiene una fiesta en preparación. El 404 no distingue
entre "no existe" y "no te corresponde". Es el mismo criterio que las órdenes ajenas en
Ventas, y el contraste es el mismo: `ProductoraNoGestionableException` sí es 403 porque la
productora es pública, mientras que un borrador no.

*Decisión sobre `CANCELADO`:* se oculta **solo el borrador**, no "todo lo que no esté
publicado". Un evento cancelado ya fue público, pudo vender entradas, y la pantalla de "Mis
órdenes" (`useEventos`) resuelve el nombre de cada evento contra este mismo endpoint: si se
ocultara, un comprador dejaría de ver el evento de su propia orden. Además, quien abre el
link de una fiesta cancelada tiene que enterarse de eso, no leer "no existe";
`DetalleEventoPage` muestra "Este evento fue cancelado". Restringirlo a "solo quien tiene
órdenes" exigiría que Eventos consulte a Ventas, que ya depende de Eventos: sería un ciclo.
Desde PAS-35 hay una operación que lleva un evento a `CANCELADO` (`POST .../cancelacion`), y esta
decisión no cambió. Un evento ya pasado tampoco se oculta: la fecha no cambia el estado.

*Hallazgo fuera de alcance:* Ventas **no** verifica que el evento esté publicado al agregar
al carrito. `consultarDisponibilidad` responde para cualquier tipo de entrada, así que
alguien que adivine el id de un tipo de entrada de un borrador podría comprarlo. Se deja
anotado para un issue propio. **Sigue presente al 14/11 (también en la compra como invitado y
para eventos cancelados): issue PAS-37.** *Actualización PAS-35:* del lado de Eventos quedó
cerrado: `consultarDisponibilidad` devuelve `hayDisponibilidad=false` y `descontarCupo` rechaza
con `CupoInsuficienteException` (409) si el evento no admite ventas. Así, confirmar la compra
falla para un borrador o un cancelado. ~~A Ventas solo le queda rechazar ya en
`agregarItem`~~ **Corregido en PAS-37 (DEF-001, `docs/defectos.md`):** Ventas rechaza con 409
(`EntradaNoDisponibleException`, mensaje genérico) al agregar al carrito con cuenta y como
invitado, y valida **antes de cobrar** al confirmar; `descontarCupo` queda como última barrera
dentro de la transacción. Demo: `docs/http/14-compra-fuera-de-venta.http`.

**Página pública de productora (PAS-26):** `/productoras/:id` es una ruta **pública**
(`PaginaProductoraPage`) con el nombre comercial, la descripción y la grilla de los eventos
**publicados** de esa productora. Convive con las privadas `/productoras/:id/backoffice` y
`/productoras/:id/eventos`, porque React Router elige la ruta por especificidad y no por orden.
Desde el detalle de un evento, el nombre del organizador lleva a esa página, y desde el
backoffice hay un link "Ver página pública". La cartelera suma un buscador por nombre o lugar,
que filtra en el cliente sobre lo ya cargado y no distingue mayúsculas ni tildes; el selector
de productora ya usaba `?productora=` en la URL, así que el filtro se puede compartir y
sobrevive a un F5. La tarjeta de evento se extrajo a `eventos/TarjetaEvento.tsx` y la usan las
dos grillas, sin duplicar el markup.

*Para el oral, interfaces bien diseñadas:* **no hizo falta backend nuevo.** El contrato de
Eventos ya tenía `listarEventosPublicadosDeProductora` (expuesto como
`GET /api/eventos?productora={id}`) y Productoras ya publicaba un `ProductoraDTO` con los datos
públicos, sin el padrón de miembros. Una funcionalidad entera de la visión de producto se armó
solo combinando operaciones que ya estaban en los contratos. Es la prueba de que las interfaces
se diseñaron por lo que el negocio necesita y no por la pantalla del momento.

**Ventas cobra con el `ServicioDePagos` real (PAS-29):** el Port se diseñó para este momento
(Javadoc de `PasarelaDePago`, §4.9) y cumplió — `PasarelaDePagoReal` reemplaza a
`PasarelaDePagoSimulada` sin tocar `ConfirmacionDeCompra` ni el límite transaccional. Dos
huecos de contrato se resolvieron explícitamente: `PasarelaDePago.cobrar` pasó a llevar
`referencia` (un UUID generado antes de cobrar, porque la orden todavía no tiene id) y
`DatosDeTarjetaDTO` propio de `ventas` — no el de `pagos`, para no filtrar la forma de un
módulo ajeno en el contrato público de este (`VentaService.confirmarCompra`,
`ConfirmarCompraRequest`); y `PagoService` ganó `revertir(Long idPago)`, con un estado nuevo
`EstadoDePago.REVERTIDO` y dos excepciones (`PagoNoEncontradoException` → 404,
`ReversionNoDisponibleException` → 409) para distinguir "no existe" de "no admite la
operación en su estado actual".

**La decisión sobre `PasarelaDePagoSimulada`: se borró, junto con su test.** No se dejó bajo
un `@Profile` — no hay ningún escenario donde siga cumpliendo un rol: los tests de
integración de `ConfirmarCompraTest` ya corren contra el mock HTTP real de `pagos` en el
mismo proceso, que es exactamente lo que la simulada imitaba. Mantenerla viva solo habría
agregado un segundo bean `PasarelaDePago` a desambiguar sin necesidad real.

**El episodio de Modulith, igual que en §4.4 — y reproducible del mismo modo.** Escribir
`PasarelaDePagoReal` (que importa `PagoService`, sus DTOs y sus excepciones) *antes* de
declarar `"pagos", "pagos :: dto"` en el `package-info` de `ventas` hizo fallar
`noHayViolacionesDeFrontera()` con seis violaciones distintas, una por cada tipo de `pagos`
que el adapter nuevo tocaba — el build, no una revisión de código, fue quien lo dijo. Quedó
declarado recién después de confirmar ese mensaje.

**Un bug real que la propia tarea destapó, no relacionado con `ventas`:** el self-call HTTP
que `PagoServiceImpl` le hace al mock de la pasarela (`/mock/pasarela-pago/cobros`) pasaba
por el mismo `SecurityFilterChain` que el resto de la API — y, como esa llamada saliente no
manda ningún header `Authorization`, el filtro general `anyRequest().authenticated()` le
respondía 401 a su propio backend. Nadie lo había notado porque ningún test anterior ejercía
esa llamada contra un servidor real (`PagoController` se probaba con `curl`, un humano
autenticado; `PagoServiceImpl` nunca se ejercitó dentro de un `@SpringBootTest` con un puerto
real escuchando). `ConfirmarCompraTest` tuvo que pasar a `webEnvironment = DEFINED_PORT` para
que la llamada saliente de verdad golpeara un servidor — y ahí apareció. Se resolvió con un
`permitAll` explícito sobre `POST /mock/pasarela-pago/**` en `ConfiguracionDeSeguridad`: un
proveedor de pago real tiene su propio esquema de autenticación, nunca las credenciales de
Passly, así que el mock que lo simula tampoco debería exigirlas.

**Checkout con tarjeta (PAS-30):** `frontend/src/ventas/CarritoPage.tsx` pasa a pedir los datos
de tarjeta en el paso "Datos y pago" (`FormularioTarjeta.tsx`, nuevo) y mandarlos en el body de
`POST /api/ventas/ordenes`, con validación de cliente espejo de `DatosDeTarjetaDTO` (`tarjeta.ts`)
que evita una llamada de red para un dato que ya se sabe inválido — el backend sigue siendo la
autoridad: si de todos modos devuelve 400, sus mensajes por campo pisan a los del cliente.

**La tarjeta nunca se persiste, a propósito.** Vive solo en el `useState` de `CarritoPage` (nunca
en `sessionStorage`/`localStorage`, que es donde vive el resto del estado de sesión del front,
ver `lib/auth/session.ts`) y se resetea al confirmar la compra, antes de navegar a la orden —
ningún dato de tarjeta sobrevive más allá de la pantalla de pago, ni siquiera en memoria. Mismo
criterio que ya aplican `pagos.internal.datos.Pago` y `pagos.dto.DatosDeTarjetaDTO` del lado del
backend (CLAUDE.md §9, PAS-7): un dato sensible no sale, ni dura, más allá de donde hace falta.

**Anti-doble-clic sin código nuevo.** El botón de pago ya quedaba deshabilitado mientras
`procesando` desde PAS-18 (evitar un segundo clic mientras la primera confirmación está en
vuelo); PAS-30 no necesitó tocar esa lógica, solo sumarle la validación de tarjeta antes de
llegar a ese estado.

**Un detalle de contrato que solo apareció probando contra el backend real, no leyendo el
código:** el 400 de validación de `POST /api/ventas/ordenes` devuelve las claves de `errores`
con el prefijo del campo contenedor (`tarjeta.numero`, no `numero`) — porque `tarjeta` es un
`@Valid` anidado dentro de `ConfirmarCompraRequest`, y así es como Spring nombra los errores de
binding de un objeto anidado. `tarjeta.ts` expone `quitarPrefijoTarjeta` para esto; sin ella, un
400 real no habría coloreado ningún campo a pesar de que el payload de error ya traía el mensaje
correcto.

**JWT (PAS-33).** `POST /api/auth/login` canjea email + contraseña por un JWT HS256 (emisor
`passly`, 2 h, clave `PASSLY_JWT_SECRET` de al menos 32 bytes; ver §4.11). El backend dejó de
aceptar HTTP Basic: el resource server de Spring Security valida firma, emisor y vencimiento, y
`ConvertidorDeJwtAAutenticacion` arma la `Authentication` con `sub` = id del usuario, así que
ningún controller cambió. **Decisión para el oral:** el rol no sale del claim `rol` sino que se
lee de Usuarios en cada request, porque cambia durante la sesión (crear productora habilita
`ORGANIZADOR`); con el claim, quien acaba de crear su productora recibiría 403 hasta volver a
loguearse. Tests: `AutenticacionJwtTest` (token adulterado, otra clave, `alg: none`, vencido,
otro emisor, cuenta inexistente, rol leído en vivo) y `RespuestaNoAutenticadaTest`, que corre
contra Tomcat real porque MockMvc no detectaba que el 401 salía en ISO-8859-1 (acentos rotos).
Los `.http` de `docs/http/` hacen login primero y reusan el token.

**JWT en la app web (PAS-34).** `lib/auth/session.ts` guarda `{ usuario, token, expiraEn }` y
**nunca el password**: la clave viaja una sola vez, en `POST /api/auth/login`, y muere con el
formulario (con Basic quedaba en claro en `sessionStorage` toda la pestaña, porque había que
re-armar el header en cada request). Una sesión guardada con la forma vieja se descarta al leerla.
El registro hace el alta y enseguida el login; si ese login fallara, manda a `/login` avisando que
la cuenta quedó creada. `httpClient` manda `Bearer`; ante un 401 **con** token (vencido,
adulterado o de una cuenta borrada) borra la sesión y dispara `passly:sesion-vencida`:
`AuthContext` pone el usuario en `null` y `App.tsx` lleva a `/login` con `from` (también desde
pantallas públicas, porque el backend da 401 a un token inválido en cualquier ruta). El login se
manda con `anonimo: true`, sin token, para que uno viejo no lo bloquee. Al recargar la página, un
token cuyo `expiraEn` ya pasó no cuenta como sesión. La cola serial se quedó, porque la rotación
del `JSESSIONID` sigue con JWT.

**Patrón State (PAS-35).** `Evento` ya no decide con `if (estado == ...)`. Cada operación que
depende del ciclo de vida (`publicar`, `cancelar`, `editarDatos`, `sumarTipoEntrada`,
`editarTipoEntrada`, `ampliarCupo`, `admiteVentas`) delega en un objeto `EstadoDeEvento`. Hay
una clase por estado: `Borrador`, `Publicado` y `Cancelado`, todas package-private en
`eventos/internal/datos/`. Cada una implementa lo que admite y, para lo que no admite, lanza la
misma excepción que antes daba 409 (`TransicionDeEstadoInvalidaException` /
`EdicionDeEventoInvalidaException`). La matriz de PAS-19 no cambió. Se sumó la transición que
faltaba: **cancelar** (`POST /api/eventos/{id}/cancelacion`, mismo estilo y misma autorización que
`.../publicacion`).
- Válido: `BORRADOR → CANCELADO` y `PUBLICADO → CANCELADO`.
- 409: cancelar un cancelado y publicar un cancelado.

En la web, la gestión del evento tiene un botón "Cancelar evento" con diálogo de confirmación.
Los reintegros quedan **fuera de alcance**; el aviso a los compradores se agregó en PAS-54.

*Para el oral, "enum en la base, comportamiento en clases":*
- La columna `eventos.evento.estado` sigue siendo `@Enumerated(STRING)`: el esquema no cambió y
  el `EstadoEvento` público sigue siendo un enum, porque es **contrato** (viaja en `EventoDTO` y
  lo lee el frontend).
- El objeto de estado **no se persiste**. `EstadoDeEvento.de(estado)` lo resuelve desde el enum
  con un `switch` exhaustivo sobre singletons sin atributos.
- Por qué así y no de otra forma:
  - Persistir el nombre de la clase con un `@Convert` ataría las filas al nombre de una clase
    Java: un refactor rompería la base.
  - Poner métodos abstractos en el enum público metería reglas de negocio en el contrato que ven
    los demás módulos.
- Ventajas que se pueden mostrar:
  - El `switch` sin `default` hace que agregar un estado al enum **no compile** hasta que tenga
    su clase.
  - La interfaz es `sealed`.
- Cómo aplican el cambio los estados: llaman a mutadores package-private de `Evento`
  (`pasarA`, `aplicarDatos`…) que no vuelven a chequear el estado. Por eso viven en el mismo
  paquete que la entidad.

*`admiteVentas()` corta las ventas de verdad:* `consultarDisponibilidad` y `descontarCupo` lo
consultan, así que no se puede comprar ni un borrador ni un evento cancelado, aunque el tipo de
entrada ya estuviera en un carrito (ver la actualización de PAS-25 arriba).
- Efecto colateral: dos casos de `EdicionDeEventoTest` vendían sobre un borrador para probar
  "cupo total nunca < vendidas". Ese escenario ya no existe, así que la invariante se prueba en
  `TipoEntradaTest`, unitario, donde vive.
- Los fixtures de `DescuentoDeCupoTest` y `ConfirmarCompraTest` ahora publican el evento antes
  de vender.

*Tests:* `MatrizDeEstadosDeEventoTest` es **unitario puro**, sin Spring. Cubre la matriz completa
estado × operación (18 combinaciones), además de `admiteVentas`, las reglas de publicar y el
rechazo de `descontarCupo`. `CancelacionDeEventoTest` (integración, JWT real) fija dos cosas:
cancelar dos veces da 200 y después 409 con ProblemDetail, y una productora no puede cancelar
el evento de otra (403).

**Un ADR por patrón (PAS-36).** `docs/adr/` suma ADR-003 (Facade), ADR-004 (Adapter/Port),
ADR-005 (DAO), ADR-006 (State) y ADR-007 (componente stateful), con el mismo formato que ADR-001 y
ADR-002, más un índice en `docs/adr/README.md`. Cada ADR cita las clases y los tests donde se ve
el patrón, y no contradice a los dos de arquitectura: el Facade y el carrito dependen de la
transacción local de ADR-001, y el DAO respeta un esquema por componente (ADR-002). No hay cambios
de código.

*Para el oral, lo que cada ADR reconoce como costo (y que conviene decir antes de que lo
pregunten):*
- **Facade:** la compra como invitado entra por `CompraInvitadoService`, no por `VentaService`.
  Comparte `PasarelaDePago` y `ConfirmacionDeCompra`, así que la regla no está duplicada, pero el
  Facade no es la única puerta.
- **Adapter:** hay dos `DatosDeTarjetaDTO` y dos `PagoRechazadoException` con el mismo nombre.
  No es duplicación: cada uno es el contrato de su módulo, y solo `PasarelaDePagoReal` traduce.
- **DAO:** los repositorios son `public` por la visibilidad de Java; la frontera la cuida Modulith.
- **State:** con tres estados un `switch` alcanzaría. Se justifica por las siete operaciones que
  dependen del estado y porque `sealed` + `switch` exhaustivo impiden agregar un estado a medias.
- **Stateful:** no escala horizontalmente sin sesiones pegadas. Es el trade-off declarado.

**Portada de evento y cartelera con tarjetas-imagen (PAS-47).** La productora sube la portada del
evento (JPG, PNG o WebP, hasta 2 MB), y la cartelera y la página pública de la productora la muestran
como tarjeta vertical 4:5. Toda la tarjeta es el link al detalle, sin botón ni precio, al estilo
FlashPass (Figma Web 25 a 27). Sin portada, la tarjeta muestra el nombre sobre un degradado.
- **Dónde se guarda:** en la base, tabla `eventos.portada` (`bytea`), y no en disco ni en un bucket.
  No suma infraestructura, viaja con los backups y entra en la misma transacción que marca el evento.
  El costo es el tamaño de la base, de ahí el límite de 2 MB. Va en una tabla aparte para que la
  cartelera no lea imágenes: `evento.portada_actualizada_en` alcanza para armar `portadaUrl`
  (`/api/eventos/{id}/portada?v=...`), que cambia con cada subida.
- **State:** `EstadoDeEvento.cambiarPortada`. Borrador y publicado la admiten, porque cambiar la
  imagen no perjudica a quien compró. Cancelado responde 409. Está en la matriz de
  `MatrizDeEstadosDeEventoTest`.
- **Seguridad:** el tipo se detecta por la firma del archivo (primeros bytes) en `ValidadorDePortada`,
  nunca por el `Content-Type` del cliente; SVG queda afuera porque puede llevar scripts. Subir y quitar
  llevan la misma autorización que editar un evento. Leer es `permitAll` (un `<img>` no manda
  token), pero la portada de un borrador da 404 al público, con el mismo criterio que PAS-25.
- **Cache:** `GET /api/eventos/{id}/portada` responde con `ETag` y, ante `If-None-Match`, con
  **304** sin bytes. Adelanta el requisito de ETag del 30/11.
- **Tamaño:** más de 2 MB lo corta Tomcat antes de leer el archivo y responde **413** con
  ProblemDetail. `server.tomcat.max-swallow-size` evita que el navegador vea un error de red en vez
  del 413.
- **Tests:** `PortadaDeEventoTest` (integración, JWT real) y `ValidadorDePortadaTest` (unitario).
  Demo: `docs/http/15-portada-evento.http`. El perfil `demo` sube portadas generadas
  (`resources/demo/portadas/`) con el mismo contrato que usa la API.

**Asistente de IA con gateway propio (PAS-57, 28/11).** Es la funcionalidad de IA que pide la
consigna (eje E). En el alta o la edición de un borrador, "Sugerir descripción con IA" propone un
texto armado con nombre, fecha, lugar y las ideas del organizador. La propuesta aparece aparte y
**nunca se guarda sola**. Detalle y casos de prueba en [`docs/ia.md`](docs/ia.md).
- **Módulo `asistente`** con `allowedDependencies = {}`: no lee la base ni consulta otros
  componentes. El modelo solo recibe lo que el organizador escribió, así que no puede filtrar
  datos de otro usuario: la fuga de datos está descartada por diseño, no por un filtro. Lo afirma
  `EstructuraDeModulosTest`.
- **Port `ModeloDeLenguaje` + Adapter `GatewayDeIa`** (mismo patrón que ADR-004), con 2 s de
  conexión y 5 s de lectura. Arma su propio `RestClient` desde el builder para no volver ambiguo
  el `@Bean RestClient` de `pagos`.
- **`ia-gateway/`** (Node 22, sin dependencias): es el único que conoce la API key. Corta al
  proveedor a los 4,5 s, limita a 10 pedidos por minuto por usuario (429) y loguea sin contenido.
  No publica puerto. Es el componente en otra tecnología (punto extra de heterogeneidad).
- **Sin key por defecto** (`PASSLY_IA_API_KEY` es opcional): el gateway responde 503 y la web
  muestra "No pudimos sugerir una descripción… Podés escribir la descripción vos y guardar el
  evento igual". G1 no depende de una cuenta paga.
- **Defensas OWASP LLM:**
  - Las instrucciones van solo en el prompt de sistema. Los datos van en un bloque
    `<datos_del_evento>` con `<` y `>` neutralizados.
  - `ValidadorDeDescripcion` (backend) descarta las salidas vacías, las de más de 800
    caracteres, las que traen URL o email, las que repiten el marcador del prompt y las que
    responden `FUERA_DE_DOMINIO`.
- **Tests:** 31 en el backend (unitarios, Adapter contra un servidor HTTP real con timeout de
  verdad, e integración con el gateway caído) y 16 en el gateway (`node --test`, job propio en
  el CI).

**Historias, trazabilidad y casos (PAS-55, 29/11).** `docs/funcional.md` define HU-01 a HU-16 en
Dado/Cuando/Entonces, con MoSCoW y criterios con id (`HU-XX.Cn`). La matriz criterio → caso → test →
resultado → evidencia → defecto y la especificación de casos (`CP-XX-NN`, 74 % negativos o de borde)
están en `docs/entrega-final/testing.md`, partes 2 y 3. **Regla:** un criterio nuevo lleva su caso en
los dos archivos, y un PASÓ solo se anota con evidencia. Ejecutar los casos de pantalla encontró
**DEF-006** (desde "Ingresar" en el encabezado, el alta no volvía al evento), y el CI mostró dos tests
inestables, **DEF-007** y **DEF-008**; los tres están corregidos. *Para el oral, DEF-008:* un circuit
breaker es estado compartido, así que un test que provoca fallas a propósito tiene que dejarlo cerrado
para el siguiente.

**Temas visuales (PAS-56, 29/11; punto extra del Anexo §7).** Oscuro (el diseño de Figma, por
defecto) y Claro, con un selector en el encabezado y en el menú del
panel de gestión. Todo es CSS: los tokens de `theme.css` se redefinen bajo `:root[data-tema=...]`, así
que ninguna pantalla sabe qué tema está activo. `public/tema.js` aplica el tema guardado antes de
pintar y es un archivo aparte porque la CSP es `script-src 'self'`; `localStorage` solo recuerda la
elección. **Regla:** fuera de los dos bloques de tema no se escriben colores sueltos.
`e2e/temas.spec.ts` mide el contraste WCAG (≥ 4,5:1) de cada tema. Las capturas encontraron **DEF-009**
(corregido): el diálogo de cancelación seguía diciendo que no se avisaba a los compradores. **30/11:** se sacó
el tercer tema (negro puro, que se llamaba "Oscuro"); el diseño de Figma pasó a llamarse Oscuro. Un valor viejo
guardado en el navegador cae en Oscuro.

**Pruebas de API (PAS-63, 29/11).** `tests/api/passly.postman_collection.json` recorre los 51
endpoints, cada uno con un caso de éxito y uno de error, y verifica que todo error sea un
ProblemDetail. El job `api` del CI la corre con Newman contra el Compose (con `tests/api/compose.api.yml`:
gateway de IA con proveedor simulado) y publica el reporte. `verificar-cobertura.mjs` compara la
colección con los controllers: **un endpoint nuevo sin sus dos casos rompe el CI**, y la tabla
`docs/pruebas-de-api.md` se regenera desde ahí. La colección encontró **DEF-010** (corregido):
`GET /api/productoras/mias` sin sesión daba 500, porque la regla pública `/api/productoras/*` también
la capturaba. *Para el oral:* en `ConfiguracionDeSeguridad` el orden de las reglas importa: gana la
primera que coincide.

**Mediciones (PAS-64, 29/11).** `tests/carga/passly.js` (k6, 50 usuarios, 5 min sobre cartelera,
detalle y validación) dio **p95 14 ms y 0 % de errores**, en local: contra Railway la red sola suma
~1,5 s por request. `tests/mediciones/medir.mjs` corre Lighthouse y axe en 7 pantallas y saca las
capturas a 360, 768 y 1280 px: **Lighthouse 100 en todas** y axe sin violaciones tras corregir
**DEF-011** (nombre accesible del selector de productora). Todo en `docs/evidencia/`. La app móvil
quedó sin probar.

**Documentación final (PAS-65, 29/11).** En `docs/entrega-final/`: `documento-tecnico.md`/`.pdf`
(11 páginas, con un diagrama de secuencia por integración y la decisión que cambiaríamos: **el
carrito en sesión**, que obliga a una sola instancia y choca con la rotación del `JSESSIONID`),
`declaracion-ia.md`/`.pdf` (G8; faltan las partes de Simón, Juan y Federico) y
`manual-de-usuario.pdf` (los dos PDF los reemplazó el informe y el manual en LaTeX del 30/11, ver más abajo). ADR nuevos: 010 (SOAP y XXE), 011 (outbox, reemplaza el `AFTER_COMMIT` de
ADR-008), 012 (Resilience4j), 013 (gateway de IA) y 014 (429 en el login). `docs/integraciones.md`
y el diagrama SOA quedaron al día. Las capturas del manual encontraron **DEF-012** (abierto): el mail
de entradas muestra "evento 4" en vez del nombre.

**Casos y defectos en Linear (PAS-66, 29/11; G5 y G9).** La cátedra acepta Linear como tablero. Los
**casos de prueba** siguen siendo documentación (`docs/entrega-final/testing.md`, con su evidencia): en Linear
no hay un issue por caso. Cada historia tiene un ticket de implementación con la etiqueta `Caso de prueba` y un
comentario con la tabla de sus casos y su resultado real. Todos los tickets de la historia llevan `HU-XX`. Los
**defectos** sí son trabajo: DEF-001 es PAS-37 y DEF-002 a DEF-014 son PAS-69 a PAS-81, cada uno con `Bug`,
una severidad del grupo `Severidad` (`Crítica`, `Mayor` o `Menor`), su `HU-XX` y la relación con su ticket.
Quedan **3 abiertos, todos Menores y con workaround**: DEF-012 (mail con "evento 4"), DEF-013 (el F5 con un
request en vuelo, que estaba en §10 sin registrar) y DEF-014 (dos tests fallan con Java 25). El mapa
historia → ticket → defectos y los pasos para guardar la vista "Trazabilidad por HU" están en
`docs/trazabilidad.md`. **Regla:** un defecto nuevo se carga en `docs/defectos.md` **y** como issue `Bug` en
Linear; un caso nuevo, en `testing.md` y en el comentario de su ticket.

**Chequeo global y pruebas de contrato (30/11, PAS-67/PAS-68).** Revisión contra
`Criterios_Testing_TPO_Clase15.pdf` antes del tag. Faltaban las **pruebas de contrato** que pide el eje B, y
al agregarlas aparecieron cuatro defectos (DEF-015 a DEF-018, todos cerrados).
- **OpenAPI:** springdoc publica `/v3/api-docs` (solo `/api/**`). `seguridad.internal.ContratoOpenApi` hace que
  los campos opcionales admitan `null` y que toda operación declare una respuesta `default` con ProblemDetail.
  En el job `api`, Schemathesis valida cada respuesta real contra ese contrato.
- **WSDL:** `tests/contrato/contrato_wsdl.py` valida contra el esquema del WSDL las respuestas reales del mock
  de AFIP y su rechazo del XXE. `MensajeriaIntegrationTest.elPedidoSoapCumpleElEsquemaDelWsdl` cubre el lado
  consumidor.
- **Otros arreglos:**
  - DEF-012: el mail de entradas nombra el evento. La descripción viaja en la emisión, porque
    `notificaciones → eventos` sería un ciclo.
  - DEF-013: `sessionFixation().none()`.
  - El límite de login por IP pasó a `forward-headers-strategy: native`.
- **Tests nuevos:** AFIP lento cortado a los 5 s y circuito abierto.
- *Para el oral:* un `X-Forwarded-For` se lee **desde la derecha**. Lo de la izquierda lo escribe el cliente.
  Con `framework`, Spring tomaba el primer valor y un atacante salteaba el límite cambiándolo en cada intento.
  `PruebasDeSeguridadTest.unXForwardedForInventadoNoSalteaElLimitePorIp` falla con la configuración vieja.

**Cierre del 30/11: la factura llega al comprador y tres arreglos del equipo.**
- **DEF-019 ([PAS-88](https://linear.app/passly/issue/PAS-88), Mayor):** la integración SOAP guardaba el CAE o el
  rechazo, pero el comprador nunca lo veía. `GET /api/facturas/ordenes/{idOrden}` devuelve `PENDIENTE`,
  `AUTORIZADA` (con CAE) o `RECHAZADA` (con motivo), solo al dueño (ajena → 404, mismo criterio que las órdenes), y
  `EstadoDeFactura` lo muestra en el detalle de la orden. Criterio nuevo HU-15.C8. *Para el oral:* una integración
  asincrónica no termina cuando el dato se persiste, sino cuando el usuario se entera del resultado.
- **Comprobante en PDF por mail (Federico):** cuando AFIP autoriza, Facturación publica `FacturaAutorizada` (evento de
  Spring, en la raíz de `facturacion`) y Notificaciones encola un mail con un PDF de demostración (PDFBox, sin validez
  fiscal). Arista nueva `notificaciones → facturacion`; Facturación sigue sin dependencias, así que no hay ciclo.
  El listener es síncrono y corre en la transacción que registra la autorización: el mail pendiente y la factura se
  confirman juntos. `V5__adjuntos_correo.sql` suma el tipo MIME de cada adjunto.
- **DEF-020 ([PAS-86](https://linear.app/passly/issue/PAS-86), Juan):** "Ver detalle" de un evento en Mis entradas
  abría la orden entera; ahora pasa `?evento=` y muestra solo ese evento.
- **DEF-021 ([PAS-87](https://linear.app/passly/issue/PAS-87), Juan):** con Mercado Pago activo todo pago daba 402 por
  el email de pagador del sandbox. Ver `docs/mercado-pago.md`. El proveedor por defecto sigue siendo el mock.

**Informe final y manual en LaTeX (30/11, PAS-67).** El entregable de documentación es
`docs/entrega-final/Passly_Informe_Final_Grupo2.pdf`: cuerpo de 15 páginas (el límite de la consigna) y anexos, con un
diagrama de clases PlantUML por patrón (nombres reales del código) y los números del CI del tag. El manual es
`Passly_Manual_de_Usuario_Grupo2.pdf`, por rol y con capturas que saca `latex/capturar-manual.mjs` contra el Compose.
`latex/compilar.sh` regenera los dos con Docker (imagen `passly-latex`, del `latex/Dockerfile`); `generar-anexos.py`
arma los anexos de endpoints y defectos desde `pruebas-de-api.md` y `testing.md`, así no se desincronizan. Reemplazan a
`documento-tecnico.pdf` y `manual-de-usuario.pdf`, que se sacaron (`documento-tecnico.md` queda como fuente). También
se sumaron: el mail de verificación al registrarse (#68), la traza de Mercado Pago (#70) y DEF-022 (PAS-89).

**Orden de implementación sugerido** (sale del grafo de dependencias):

1. ~~`ServicioDeEventos` — primer componente implementado~~ ✅ hecho
2. ~~`ServicioDeUsuarios` — roles y credenciales, raíz del grafo~~ ✅ hecho
3. ~~`ServicioDeProductoras` — múltiples organizadores, eventos con dueño~~ ✅ hecho
4. ~~**Seguridad (PAS-6)** — HTTP Basic + `@PreAuthorize` por rol; módulo `seguridad/`~~ ✅ hecho
5. ~~`ServicioDePagos` (PAS-7) — Adapter REST hacia la pasarela de pago, sin dependencias,
   desarrollado en paralelo~~ ✅ hecho
6. ~~`ServicioDeVentas` — el stateful, con callbacks de ciclo de vida~~ ✅ hecho
7. ~~`ServicioDeTickets` — firma criptográfica del QR~~ ✅ hecho
8. ~~`ServicioDeAccesos`, Notificaciones (cola de correo) y Facturación (cola JMS)~~ ✅ hecho
9. Lo que sigue lo marca la consigna nueva: ver [`docs/plan-entregas.md`](docs/plan-entregas.md)

---

## 10. Dudas abiertas

- ~~**Stack de la app móvil**~~ **Resuelto:** React Native con Expo (`app-validador/`).
  El de la app web ya no es una duda: **React + Vite + TypeScript, implementado en
  `frontend/` (PAS-14)**.
- ~~**Fecha de la Entrega Final:** 21/12 o 30/11~~ **Resuelto:** el profe fijó 2.ª entrega el
  **16/11** y la entrega final, única, el **30/11** (§6). No hay entrega el 07/12.
- ~~**Nota mínima de la final**~~ **Resuelto:** hay que cumplir G1 a G9 y sacar **al menos 4 en
  cada eje** (A 25 %, B 25 %, C 20 %, D 20 %, E 10 %). Un eje por debajo de 4 desaprueba aunque
  el promedio alcance.
- ~~**¿La cátedra acepta Linear?**~~ **Resuelto:** sí. Linear es el tablero oficial.
- ~~**¿Qué funcionalidad de IA?**~~ **Resuelto:** asistente que sugiere la descripción del evento (PAS-57, HU-16).
- ~~**Numeración de G1 a G9**~~ **Resuelto:** está en [el plan de entregas](docs/plan-entregas.md), sección 3, tomada del PDF de Criterios de Testing.
- **¿Separar `ServicioDeInventario` de `ServicioDeVentas`?** Sigue sin resolverse, y
  PAS-8 se implementó sin esa separación: Ventas es a la vez Facade y titular del
  carrito, dos responsabilidades en un componente. El cupo en sí no está duplicado —
  vive solo en `eventos.tipo_entrada`, con `EventoService.descontarCupo` como única
  puerta de escritura —, así que lo que quedaría por extraer es específicamente el
  carrito stateful, no el stock. **El argumento de "suma un componente más" ya no
  aplica:** ya hay 10 de negocio, muy por encima del mínimo de 6. La
  decisión se juega solo en si vale la pena el diseño más limpio.
- Confirmar que la comisión maneja las mismas fechas de checkpoints. **El Checkpoint 2 figura
  el 19/10 en la consigna; en la comisión se habló del 20/10.**
- **¿Eventos "solo con link"?** Hoy todo evento publicado aparece en la cartelera. Si una
  productora quisiera difundir un evento únicamente por su link (sin listarlo), haría falta un
  atributo de visibilidad (`PUBLICO` / `SOLO_CON_LINK`). No forma parte de la visión del 18/10;
  se deja anotado por si aparece.
- **App móvil del validador:** existe (§2) pero no tiene pruebas automatizadas ni se probó en un equipo físico (tamaños y orientación); `/validar` en la web es el plan B.
- ~~**Rotación de `JSESSIONID`**~~ (`sessionFixation().none()`, ver PAS-18 en §9): con JWT **sigue
  rotando** en cada request autenticado (verificado en PAS-33; el carrito conserva los datos).
  PAS-34 mantuvo la cola serial del frontend. **Resuelto el 30/11 (DEF-013, [PAS-80](https://linear.app/passly/issue/PAS-80)):**
  `sessionFixation().none()`; un F5 con un pedido en vuelo ya no vacía el carrito. La cola serial queda.

### Deuda técnica declarada

- ~~**`ddl-auto: update` → migrar a Flyway.**~~ **Saldada el 28/11 (PAS-48).** El esquema lo
  crea Flyway desde `backend/src/main/resources/db/migration/` y Hibernate corre con
  `ddl-auto: validate`.
  - `V1__esquema_inicial.sql` es el `pg_dump --schema-only` de lo que generaba Hibernate, más el
    índice único `lower(email)` de la migración del 18/10. Ese índice, en una base nueva, nunca
    llegaba a crearse: el script corría antes de que existiera la tabla.
  - Flyway administra los nueve esquemas (`spring.flyway.schemas`) y guarda su historial en
    `eventos.flyway_schema_history`.
  - Con `baseline-on-migrate`, una base vieja creada por Hibernate se marca como V1 sin volver a
    correrlo.
  - **Regla desde ahora:** cada tabla o columna nueva lleva su `V<n>__descripcion.sql`, y una
    migración ya mergeada no se edita. Si falta, `validate` hace que el backend no arranque y
    dice qué falta.
- **Compensación del cobro, best-effort (PAS-8).** Si `ConfirmacionDeCompra.confirmar`
  falla después de que la pasarela aprobó el cobro, `VentaServiceImpl` llama a
  `PasarelaDePago.revertir` y relanza. Si *esa* llamada también fallara, el cobro
  queda huérfano y solo hay un log en `ERROR`. El outbox (PAS-51) resolvió la doble escritura
  de los mensajes, no la del cobro: la reversión sigue siendo una llamada directa a la pasarela.
  Queda declarado como deuda, no escondido.
- **Sin tabla `ventas.pago`, a propósito.** `ventas.orden` guarda una *referencia*
  al cobro (`comprobante_cobro`, `cobrada_en`), no su registro. Crear una tabla de
  pagos hoy, antes de que `ServicioDePagos` (PAS-7) exista como módulo propio, sería
  crear algo que después habría que borrar o duplicar en el esquema de ese módulo.
- **Endpoint "quién soy" — deuda de PAS-14, saldada en PAS-15.** El login del frontend es
  HTTP Basic puro (email + password) y hasta PAS-14 no existía forma de obtener el `UsuarioDTO`
  propio (con su `rol`) a partir de esas credenciales sin conocer el `id` de antemano. PAS-15
  agregó `GET /api/usuarios/me` (lee el id del principal, `Authentication#getName()`, §4.11) y
  el login se arma sobre él: valida las credenciales y, con la respuesta 200, obtiene el `rol`
  de un usuario ya existente. El registro sigue auto-iniciando la sesión con el `UsuarioDTO`
  que devuelve `POST /api/usuarios`.

## Actualizacion PAS-32 — Checkpoint 2

**Mensajeria asincrona implementada:** Ventas → Facturacion por cola P2P `orden.pagada` en Artemis Docker. Es el primero de los dos procesos async del checklist; el tópico llegó con PAS-51.
`facturacion/` tiene contrato FacturacionService, `internal/{web,negocio,datos}`, esquema `facturacion.factura` y `allowedDependencies = {}`: no existe arista Java Facturacion → Ventas. Usa un record local para deserializar el contrato JSON.
Docker Compose ya incluye broker durable, consola, redelivery y DLQ. Desde PAS-50 la factura se autoriza por SOAP contra AFIP (`ClienteAfipSoap`).
AFTER_COMMIT evita mensajes de compras revertidas; una restriccion unica + INSERT ON CONFLICT evita duplicados bajo concurrencia. Ver docs/mensajeria.md y docs/ddl-facturacion.sql.
**Saldada con PAS-51 (outbox): envio post-commit sin outbox** (al 14/11 pasa a ser requisito del 30/11: "si se apaga el broker, no se pierden mensajes", ver `docs/plan-entregas.md`). Si JMS falla, la compra sigue confirmada y se loguea ERROR con su id; no propagar hacia la compensacion del pago. Puede faltar factura y requiere conciliacion manual. Agregar outbox o Event Publication Registry en una entrega posterior.

## Actualizacion PAS-31 — ServicioDeAccesos

Accesos implementado con esquema `accesos.validacion`, DTO propio y frontend `/validar` con camara + ingreso manual. Ver docs/accesos.md y docs/ddl-accesos.sql.
La operacion sensible del VALIDADOR ya esta implementada: `@PreAuthorize` por rol y `ProductoraService.puedeValidarEntradas` por membresia DUENIO/STAFF/VALIDADOR. El usuario sale del principal autenticado.
Tickets conserva la custodia de su estado: UPDATE condicional EMITIDO→USADO, con usadoEn y chequeo de firma/evento antes de consumir. Dos solicitudes concurrentes producen un VALIDO y un YA_USADO; el segundo conserva el primer usadoEn. Auditoria y consumo comparten transaccion.
Usuarios sigue sin dependencias (Tickets depende solo de `mensajeria`, PAS-51); Facturacion tambien es independiente de otros componentes. Accesos no accede a internos de Tickets. La suscripcion a `ticket.emitido` llegó con PAS-51 (`PrecargaDeTickets`).
