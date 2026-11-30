# Passly: documento técnico final

> **El entregable es el [informe final en PDF](Passly_Informe_Final_Grupo2.pdf)** (LaTeX, 30/11), que actualiza este
> documento: números del CI del tag, diagramas de clases por patrón y DEF-012/DEF-013 ya cerrados. Este archivo queda
> como fuente de trabajo.

**Desarrollo de Aplicaciones II (3.4.218), UADE, 2.º cuatrimestre 2026, comisión Lunes TM.**
**Equipo:** Simón Forteza, Federico Torcini, Juan Segundo Addamo y Lucio Dillon.
**Corte:** 29/11/2026, rama `develop`. Repositorio: <https://github.com/SimonForteza/Passly>.

Este documento explica **cómo está construido Passly y por qué**. El detalle de cada decisión está
en los ADR de [`docs/adr/`](../adr/README.md); el de las pruebas, en el
[documento de testing](testing.md); el funcional, en [`funcional.md`](../funcional.md).

---

## 1. Qué es Passly

Passly vende y valida entradas para eventos. Una productora publica su evento y comparte el link;
el comprador paga con tarjeta a través de una pasarela externa y recibe **una entrada con un QR
firmado por cada lugar**; en la puerta, un validador escanea el QR y el sistema lo marca como
usado, sin que se pueda usar dos veces.

El producto se definió con cinco recorridos, y los cinco funcionan de punta a punta:

1. La productora crea y publica eventos y comparte su link.
2. Quien llega por ese link compra ahí mismo, con o sin cuenta, y vuelve al evento si se registra.
3. Quien entra sin link elige desde la cartelera de todas las productoras.
4. La compra cobra con la pasarela integrada y emite un QR firmado por entrada.
5. El validador escanea el QR en la puerta: se verifica la firma, que sea de un evento de su
   productora y que no se haya usado.

Alrededor de ese núcleo hay facturación ante AFIP, avisos por correo (compra, invitaciones y
cancelación), invitaciones de equipo, un asistente de IA para redactar descripciones y una app
móvil para validar.

**Forma del sistema:** un backend (Spring Boot 4.1.3, Java 21), una app web (React + Vite +
TypeScript), una app móvil del validador (React Native, Expo), un broker JMS (ActiveMQ Artemis),
un gateway de IA en Node y PostgreSQL (Supabase en el entorno desplegado). Todo levanta con un
solo `docker compose up`.

## 2. Arquitectura

### 2.1 Monolito modular

El backend se despliega como **un solo artefacto**, pero está dividido en **doce módulos** con
fronteras que se verifican en el build ([ADR-001](../adr/ADR-001-monolito-modular-vs-microservicios.md)).

- Cada módulo publica una **interfaz** (`EventoService`, `VentaService`…) y sus DTO. Todo lo demás
  vive en `internal/` y no se puede usar desde afuera.
- Cada módulo declara en su `package-info.java` de qué módulos puede depender
  (`@ApplicationModule(allowedDependencies = …)`).
- **Spring Modulith** verifica las dos reglas en cada build (`EstructuraDeModulosTest`). Si un
  módulo toca los internos de otro, o aparece una dependencia no declarada o un ciclo, el build
  falla. La frontera no es una convención del equipo: es una condición de compilación.

**Por qué no microservicios:** el flujo crítico (descontar cupo, registrar la orden y emitir los
tickets) tiene que ser transaccional, y la consigna exige transacciones declarativas. Repartido en
procesos, habría que reemplazarlas por una saga con compensaciones: el costo de una arquitectura
distribuida sin ninguno de sus beneficios, porque se despliega como una sola unidad.

```mermaid
flowchart LR
    ventas --> eventos
    ventas --> usuarios
    ventas --> tickets
    ventas --> pagos
    ventas --> notificaciones
    ventas --> mensajeria
    eventos --> productoras
    productoras --> usuarios
    productoras --> notificaciones
    notificaciones --> tickets
    notificaciones --> usuarios
    tickets --> mensajeria
    accesos --> tickets
    accesos --> eventos
    accesos --> productoras
    seguridad --> usuarios
    facturacion
    asistente
    pagos
    classDef raiz fill:#e8f5e9,stroke:#2e7d32
    class usuarios,facturacion,asistente,pagos,mensajeria raiz
```

*Grafo de dependencias entre módulos, tal como lo declaran los `package-info.java`. En verde, los
módulos sin dependencias salientes. `facturacion` no depende de `ventas`: recibe la orden pagada
por la cola. `eventos` no depende de `usuarios`: la identidad le llega por `productoras`.*

| Módulo | Responsabilidad | Estado |
|---|---|---|
| `usuarios` | Cuentas, roles y credenciales (BCrypt) | Stateless |
| `productoras` | Identidad comercial y padrón de miembros, invitaciones | Stateless |
| `eventos` | Eventos, tipos de entrada, cupos, portada y su ciclo de vida (State) | Stateless |
| `ventas` | Carrito y compra (Facade), compra como invitado, aviso de cancelación | **Stateful** (carrito) |
| `pagos` | Adapter REST hacia la pasarela (mock o Mercado Pago), con resiliencia | Stateless |
| `tickets` | Emisión de un QR firmado (HMAC-SHA256) por entrada y su uso único | Stateless |
| `accesos` | Validación en la puerta y auditoría de intentos | Stateless |
| `notificaciones` | Cola de correo con reintentos y mail con las entradas | Stateless |
| `facturacion` | Factura de cada orden pagada ante AFIP (SOAP) | Stateless |
| `mensajeria` | Outbox y despacho a la cola y el tópico | Stateless |
| `asistente` | Sugerencia de descripción con IA, a través del gateway | Stateless |
| `seguridad` | JWT, autorización, CORS, límite de login y errores en ProblemDetail | Stateless |

### 2.2 Capas dentro de cada módulo

Cada módulo repite la misma estructura: `internal/web` (controllers y manejo de errores, sin
lógica de dominio), `internal/negocio` (reglas y límites transaccionales) e `internal/datos`
(entidades JPA y repositorios Spring Data). Las entidades **nunca** salen del módulo: las fronteras
se cruzan con DTO.

### 2.3 Persistencia

Una sola base PostgreSQL con **un esquema por módulo** (`usuarios`, `eventos`, `ventas`…)
([ADR-002](../adr/ADR-002-esquema-por-componente-vs-base-por-componente.md)). No hay joins ni
claves foráneas entre esquemas: un módulo referencia a otro por id y la integridad la impone el
negocio (por ejemplo, Eventos pregunta a Productoras si quien opera puede gestionar esa
productora). El esquema lo versiona **Flyway** y Hibernate solo valida (`ddl-auto: validate`).

Mantener una sola base permite que la compra sea **una transacción local**: `descontarCupo` de
Eventos se une a la transacción de Ventas por propagación `REQUIRED`, y un solo commit cubre los
dos esquemas. Una base por módulo habría obligado a una saga.

### 2.4 Stateful y stateless

`CarritoDeCompra` es un bean `@SessionScope`: una instancia por sesión HTTP, que crea y destruye el
contenedor ([ADR-007](../adr/ADR-007-componente-stateful-carrito-session-scope.md)). Guarda la
selección durante 5 minutos, no reserva cupo (el cupo se verifica al pagar) y recuerda a su dueño
para que una cookie ajena no dé acceso a un carrito ajeno. Todo lo demás es stateless: persistir
datos no vuelve stateful a un componente; lo que importa es el estado conversacional en memoria.

### 2.5 Seguridad

- **Autenticación:** `POST /api/auth/login` canjea email y contraseña por un **JWT HS256** de 2 h.
  El resto de la API valida firma, algoritmo, emisor y vencimiento antes de llegar a un controller.
  El `sub` es el id del usuario.
- **Autorización en dos ejes:** el **rol** global (`@PreAuthorize`, en los controllers) dice qué
  tipo de operaciones puede hacer alguien; la **membresía** en la productora (`DUENIO`, `STAFF`,
  `VALIDADOR`) dice sobre qué eventos. Un organizador de otra productora recibe 403; un borrador o
  una orden ajenos responden **404**, para no confirmar que existen.
- El **rol se lee vigente** de Usuarios en cada request, no del token: crear una productora
  habilita el rol de organizador sin volver a iniciar sesión.
- Además: **429** ante fuerza bruta en el login ([ADR-014](../adr/ADR-014-limite-de-intentos-de-login.md)),
  headers de seguridad, CORS con un solo origen, cookie `HttpOnly`/`Secure`/`SameSite` y todos los
  errores en **Problem Details** (RFC 9457) sin traza.

### 2.6 Transacción de la compra

La compra separa lo que se puede deshacer de lo que no:

1. `VentaServiceImpl` (sin `@Transactional` de clase) **cobra primero**, fuera de cualquier
   transacción. Una llamada HTTP lenta dentro de la transacción mantendría filas bloqueadas, y un
   cobro no se deshace con un `ROLLBACK`.
2. `ConfirmacionDeCompra.confirmar` es el límite transaccional: descuenta el cupo, registra la
   orden, emite los tickets y deja los eventos en el outbox. O todo, o nada.
3. Si la confirmación falla después de cobrar, se **compensa** revirtiendo el cobro.

El límite está en un bean aparte por una razón técnica: una llamada a `this.metodo()` no pasa por
el proxy de Spring y la anotación `@Transactional` no se aplicaría
([ADR-009](../adr/ADR-009-grasp-pure-fabrication-confirmacion-de-compra.md)).

## 3. Patrones aplicados

| Patrón | Dónde | Qué resuelve | ADR |
|---|---|---|---|
| **Facade** | `VentaService` | Una sola operación de compra que orquesta cupo, cobro, emisión y facturación | [003](../adr/ADR-003-facade-servicio-de-ventas.md) |
| **Adapter / Port** | `PasarelaDePago` → `PagoService` → `ProveedorDePago` (mock o Mercado Pago); `ClienteAfip` (SOAP); `ModeloDeLenguaje` (IA) | Una interfaz propia para cada proveedor externo; cambiar de proveedor no toca el negocio | [004](../adr/ADR-004-adapter-y-port-proveedores-externos.md) |
| **DAO** | Repositorios Spring Data en `internal/datos` | Desacopla el negocio de la persistencia | [005](../adr/ADR-005-dao-repository-spring-data.md) |
| **State** | `EstadoDeEvento`: `Borrador`, `Publicado`, `Cancelado` | Cada estado decide qué operaciones admite; una transición inválida responde **409** | [006](../adr/ADR-006-state-ciclo-de-vida-del-evento.md) |
| **Componente stateful** | `CarritoDeCompra` (`@SessionScope`) | Ciclo de vida administrado por el contenedor | [007](../adr/ADR-007-componente-stateful-carrito-session-scope.md) |
| **Observer + canales** | Cola `orden.pagada`, tópico `ticket.emitido`, evento `EventoCancelado` | Reaccionar a una compra o a una cancelación sin acoplar módulos | [008](../adr/ADR-008-observer-pubsub-orden-pagada.md) |
| **Pure Fabrication** (GRASP) | `ConfirmacionDeCompra` | El límite transaccional en un bean propio, con el cobro afuera | [009](../adr/ADR-009-grasp-pure-fabrication-confirmacion-de-compra.md) |
| **Transactional Outbox** | `Outbox`, `DespachadorDeEventos` | Con el broker apagado no se pierden mensajes | [011](../adr/ADR-011-outbox-transaccional.md) |
| **Timeout, Retry, Circuit Breaker** | `ResilienciaDePasarela`, `ClienteAfipSoap` | Un externo lento o caído no cuelga al sistema | [012](../adr/ADR-012-resiliencia-resilience4j.md) |

El **State** es el patrón de la entidad central. La columna `estado` sigue siendo un enum en la
base y en el contrato, pero las reglas viven en una clase por estado, y la interfaz `sealed` con un
`switch` exhaustivo hace que un estado nuevo no compile hasta tener su clase.

## 4. Estrategia de integración

![Diagrama de integración](../diagramas/integracion-soa.png)

*Vista general. El inventario completo, con la justificación sincrónica o asincrónica de cada
integración, está en [`integraciones.md`](../integraciones.md).*

| Integración | Protocolo | Sincronía | Si el externo falla |
|---|---|---|---|
| Pasarela de pago | REST | Síncrona, fuera de la transacción | 503 con el carrito intacto, a los 5 s como máximo |
| AFIP | SOAP / WSDL | Síncrona dentro del consumidor de la cola | La venta ya está confirmada; reintento y DLQ |
| Facturación | Cola JMS `orden.pagada` | Asíncrona | El mensaje espera en la cola o en el outbox |
| Avisos de emisión | Tópico JMS `ticket.emitido` | Asíncrona | Cada suscriptor recibe el mensaje al volver |
| Asistente de IA | HTTP al gateway | Síncrona con fallback | El organizador escribe la descripción a mano |

**Cola o tópico:** `orden.pagada` es una **cola** porque es una orden de trabajo que debe hacerse
**una sola vez** (una orden no se factura dos veces). `ticket.emitido` es un **tópico** porque
avisa un hecho que interesa a **varios** que no se conocen: Notificaciones manda el mail con los QR
y Accesos precarga la huella de cada QR.

### 4.1 REST: la pasarela de pago

```mermaid
sequenceDiagram
    autonumber
    actor C as Comprador
    participant V as Ventas
    participant R as Resiliencia (Resilience4j)
    participant P as Pasarela (mock o Mercado Pago)
    participant T as ConfirmacionDeCompra (transacción)
    C->>V: POST /api/ventas/ordenes (Idempotency-Key)
    V->>R: cobrar(referencia, tarjeta)
    R->>P: POST /cobros (timeout 5 s, circuit breaker)
    alt aprobado
        P-->>R: APPROVED
        R-->>V: comprobante
        V->>T: confirmar (cupo, orden, tickets, outbox)
        alt la confirmación falla (por ejemplo, sin cupo)
            T-->>V: excepción y rollback
            V->>P: revertir(cobro)
            V-->>C: 409, carrito intacto
        else confirmada
            T-->>V: orden
            V-->>C: 201 con la orden
        end
    else rechazado
        P-->>V: DECLINED
        V-->>C: 402, carrito intacto
    else lenta, caída o circuito abierto
        R-->>V: PasarelaDePagoNoDisponible
        V-->>C: 503 con Retry-After, carrito intacto
    end
```

La **Idempotency-Key** hace que repetir el pedido con la misma clave devuelva la misma orden sin
volver a cobrar. Nunca se reintenta automáticamente un timeout: no se sabe si del otro lado se
cobró ([ADR-012](../adr/ADR-012-resiliencia-resilience4j.md)).

### 4.2 Cola `orden.pagada` y SOAP con AFIP

```mermaid
sequenceDiagram
    autonumber
    participant T as ConfirmacionDeCompra
    participant O as Outbox (base)
    participant D as DespachadorDeEventos
    participant Q as Cola orden.pagada
    participant F as Facturación
    participant A as AFIP (SOAP)
    T->>O: INSERT evento (misma transacción que la compra)
    Note over T,O: commit: la compra y el evento, o ninguno
    loop cada 2 s
        D->>O: SELECT pendientes FOR UPDATE SKIP LOCKED
        D->>Q: enviar (sesión JMS transaccional)
        D->>O: marcar publicado
    end
    Q->>F: entregar mensaje
    F->>F: INSERT factura ON CONFLICT (idempotente)
    F->>A: AutorizarRequest (timeout 5 s, sin DTD)
    alt autorizada
        A-->>F: CAE
        F->>F: factura AUTORIZADA, ACK
    else Fault de negocio (CUIT inválido)
        A-->>F: Fault CuitInvalido
        F->>F: factura RECHAZADA con el motivo, ACK
    else Fault técnico, timeout o XML con DTD
        F-->>Q: rollback: se reentrega (3 veces, luego DLQ)
    end
```

La factura está **fuera de la compra a propósito**: AFIP es lento y puede estar caído, y una
llamada dentro de la transacción mantendría filas bloqueadas con un efecto que no se puede
deshacer. Si AFIP está caído, la venta ya está confirmada y el mensaje se reintenta desde la cola.
El parser no acepta DTD ni entidades externas (XXE) en tres capas: SAAJ, JAXB y el propio mock
([ADR-010](../adr/ADR-010-soap-afip-y-proteccion-xxe.md)).

### 4.3 Tópico `ticket.emitido`

```mermaid
sequenceDiagram
    autonumber
    participant K as Tickets
    participant O as Outbox
    participant D as Despachador
    participant TO as Tópico ticket.emitido
    participant AC as Accesos
    participant N as Notificaciones
    participant S as SMTP
    K->>O: INSERT TicketEmitido (huellas de los QR), misma transacción
    D->>TO: publicar
    par suscripción durable de Accesos
        TO->>AC: entregar
        AC->>AC: precarga huella e id de evento (ON CONFLICT)
    and suscripción durable de Notificaciones
        TO->>N: entregar
        N->>N: registra la entrega de la orden (ON CONFLICT)
        N->>N: encola el correo con un PNG por QR
        N->>S: envío con reintento creciente
    end
```

Con el broker apagado, la compra se confirma igual y los dos eventos quedan en el outbox hasta que
vuelve: lo prueba `MensajeriaOutboxIntegrationTest` apagando el broker en medio del test. El tópico
transporta **huellas** (SHA-256) de los QR, nunca el contenido que habilita el ingreso.

### 4.4 Gateway de IA

```mermaid
sequenceDiagram
    autonumber
    actor O as Organizador
    participant AS as Asistente (backend)
    participant G as ia-gateway (Node)
    participant M as Proveedor del modelo
    O->>AS: POST /api/asistente/descripciones (rol ORGANIZADOR)
    AS->>G: datos del formulario (conexión 2 s, lectura 5 s)
    G->>G: límite de 10 pedidos por minuto por usuario
    G->>M: prompt de sistema + datos delimitados (corte a los 4,5 s)
    M-->>G: texto
    G-->>AS: descripción
    AS->>AS: ValidadorDeDescripcion (sin URL, email, prompt ni más de 800 caracteres)
    alt pasa la validación
        AS-->>O: sugerencia (no se guarda sola)
    else sin key, caído, lento, 429 o salida rechazada
        AS-->>O: 503 o 429: "escribí la descripción a mano"
    end
```

La API key vive **solo** en el gateway. El módulo `asistente` no tiene dependencias
(`allowedDependencies = {}`): el modelo solo recibe lo que escribió el organizador, así que **no
puede filtrar datos de otros usuarios porque nunca los tiene**. Sin key, el sistema funciona igual
([ADR-013](../adr/ADR-013-ia-con-gateway-propio.md)).

## 5. Calidad y verificación

| Qué | Resultado | Dónde |
|---|---|---|
| Tests del backend (unitarios, integración contra Postgres real, arquitectura) | 373, en verde en el CI (30/11) | `backend/src/test` |
| Cobertura de la capa de negocio | 97,0 % de líneas y 86,5 % de ramas (umbral 80/70, rompe el build) | JaCoCo |
| Mutation testing | 64 % (umbral 60 %, rompe el build) | PIT |
| E2E en el navegador | 9 recorridos, 3 corridas limpias por CI | Playwright |
| Pruebas de API | 51 endpoints, éxito y error en cada uno | Postman + Newman |
| Pruebas de contrato | Cada respuesta contra el OpenAPI publicado y las del mock de AFIP contra el WSDL | Schemathesis, `tests/contrato/` |
| Seguridad | gitleaks, Trivy, SonarCloud y OWASP ZAP sin alertas High | CI |
| Carga | p95 de 14 ms con 50 usuarios y 0 % de errores (local) | k6 |
| Accesibilidad | Lighthouse 100 en 7 pantallas, axe sin violaciones | `docs/evidencia/` |

Las historias de usuario (HU-01 a HU-16, en Gherkin) tienen cada criterio vinculado a un caso de
prueba y al test que lo ejecuta: la matriz está en el [documento de testing](testing.md). Los
defectos encontrados se registran en [`defectos.md`](../defectos.md), con su causa.

## 6. Despliegue y operación

### 6.1 Un solo comando

`docker compose up --build` levanta todo el sistema en un clon limpio, sin instalar Java, Maven ni
Node (condición G1): Postgres, Artemis, Mailpit, el mock de AFIP con TLS, el gateway de IA, el
backend y la web servida por nginx. Las cuatro variables obligatorias (contraseñas de la base y del
broker, y las claves del JWT y de los QR) se piden en `.env`; si falta alguna, Compose no arranca y
dice cuál. Flyway crea las tablas en el primer arranque y el perfil `demo` carga productoras,
eventos y un usuario por rol.

| Servicio | Imagen | Para qué |
|---|---|---|
| `postgres` | `postgres:17` | Una base, un esquema por módulo |
| `artemis` | `apache/artemis` con `infra/artemis/broker.xml` | Cola, tópico, reentregas y DLQ, con volumen persistente |
| `mailpit` | `axllent/mailpit` | Atrapa los correos en desarrollo (`localhost:8025`) |
| `afip-mock` | Python sin dependencias | AFIP con WSDL y TLS, modos normal, negocio, técnico y lento |
| `ia-gateway` | Node 22 sin dependencias | Única pieza que conoce la API key del modelo |
| `backend` | Temurin 21 (jar de Spring Boot) | La API |
| `web` | nginx sin privilegios | La SPA, con headers de seguridad y CSP |

### 6.2 Entorno desplegado

La web y la API están en **Railway** (<https://web-production-1548baed.up.railway.app>), con TLS
y HSTS; el broker corre como servicio privado con volumen, y la base es **Supabase** (PostgreSQL
17), por el *session pooler* del puerto 5432 (el 6543 rompe los *prepared statements* de JPA). Pasar
de local a Supabase es cambiar tres variables de entorno: el código no sabe contra qué base corre.
Hay una sola réplica del backend, por el carrito en sesión (§8).

### 6.3 Integración continua

Cada push y cada PR a `main` y `develop` corren en paralelo:

| Job | Qué verifica |
|---|---|
| Backend | Toda la suite contra Postgres real, umbral de cobertura y Trivy sobre el jar |
| Mutation testing | PIT con umbral de 60 % |
| Pruebas de API | La colección de Postman con Newman contra el Compose, y que cada endpoint tenga éxito y error |
| E2E | Tres corridas limpias de Playwright contra el Compose, Trivy sobre las imágenes y ZAP baseline |
| Seguridad | gitleaks sobre todo el historial y Trivy sobre los lockfiles |
| Frontend y gateway | Lint, build y los tests del gateway |
| Fronteras | Spring Modulith, como chequeo rápido sin base |

SonarCloud analiza cada PR y publica su *Quality Gate* como un check más.

## 7. Aprendizajes y trabajo futuro

### 7.1 Aprendizajes

- **Verificar la frontera en el build sirvió de verdad.** Cuando Eventos pasó a necesitar
  Productoras, el build falló hasta declararlo. Las fronteras no dependieron de que alguien lo
  notara en una revisión.
- **Los defectos que llegaron tarde vivían en los bordes**: entre dos módulos (comprar un evento en
  borrador), entre el backend y su mock (el mock de pagos exigía token), entre un script y
  Hibernate (el índice que no se creaba). Los tests de cada pieza estaban bien; faltaba una prueba
  que cruzara el borde.
- **Los tests compartidos tienen estado compartido.** Un circuit breaker que otro test abrió a
  propósito hacía fallar al siguiente al azar (DEF-008). La lección fue tratar ese estado como
  parte del fixture.
- **Las pruebas de API y de accesibilidad encontraron cosas que los tests unitarios no**: un 500
  donde correspondía un 401 (DEF-010) y un nombre accesible incorrecto (DEF-011).

### 7.2 Trabajo futuro

- Persistir el carrito (ver §8) y escalar el backend a más de una instancia.
- Conciliación de pagos por referencia, para el caso de un timeout con un proveedor real.
- Reintegros al cancelar un evento (hoy fuera de alcance: se avisa al comprador).
- El mail de entradas con el nombre del evento (DEF-012).
- Límite de login y del gateway en un store compartido (Redis) si hay varias instancias.
- AFIP real: certificado propio, WSAA y más operaciones de WSFE.

## 8. Qué decisión de arquitectura cambiaríamos

**El carrito stateful en la sesión HTTP.** Lo elegimos a propósito: la consigna pedía un componente
stateful y mostrar el ciclo de vida que administra el contenedor (`@SessionScope`, `@PostConstruct`,
`@PreDestroy`). Funcionó y es fácil de explicar, pero en el camino nos costó más de lo que dio:

- **Obliga a una sola instancia del backend.** El carrito vive en la memoria de un proceso: con dos
  réplicas detrás de un balanceador, el comprador perdería el carrito en cada request que cae en la
  otra. El despliegue en Railway quedó atado a una réplica.
- **Choca con la seguridad stateless.** Spring Security rota el `JSESSIONID` en cada request
  autenticado. Dos pedidos en paralelo, o un F5 con un pedido en vuelo, pierden el carrito. La web
  tuvo que encolar sus pedidos uno por uno.
- **Agregó complejidad en cada cliente.** La cookie es `Secure`, así que la prueba de carga (k6)
  tuvo que mandarla a mano; las pruebas de API y los E2E dependen de conservar la sesión.
- **Se pierde con un reinicio**, aunque el carrito no reserve cupo.

**Qué haríamos:** guardar el carrito en la base, en una tabla del esquema `ventas` asociada al
comprador (o a un token del invitado), con su vencimiento de 5 minutos como dato. El componente
pasaría a ser stateless y se podría escalar horizontalmente; el F5 y los pedidos en paralelo dejarían
de ser un problema, y la rotación del `JSESSIONID` no afectaría a nada. El costo es una escritura en
la base por cada cambio del carrito, que con los números de la prueba de carga no es una
preocupación. El componente stateful que pide la consigna se podría mostrar igual en otro lugar,
por ejemplo en una sesión de validación en la puerta.
