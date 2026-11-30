# Passly

Plataforma de venta y validacion de entradas para eventos. Ver [CLAUDE.md](CLAUDE.md) para la
arquitectura completa, el stack y las decisiones de diseno.

## Qué tiene que hacer Passly (visión de producto)

Las productoras crean eventos y comparten su link; quien entra por ese link compra ahí mismo, y
quien entra sin link elige desde la cartelera de todas las productoras. El pago pasa por la
pasarela integrada, cada entrada sale con un QR firmado, y en la puerta un validador lo escanea y
lo marca como usado. El detalle de los cinco recorridos y qué falta para cada uno está en
CLAUDE.md §1 ("Visión de producto").

> **Qué falta para aprobar:** [docs/plan-entregas.md](docs/plan-entregas.md). Tiene los
> requisitos de la 2.ª entrega (**16/11**) y de la entrega final, única (**30/11**, tag `v1.0-final`),
> el estado de cada uno y su issue en Linear (PAS-33 a PAS-40 para el 16/11).

## Estado actual

Passly es **multi-productora**: un comprador elige entre fiestas de distintos organizadores y
cada productora publica y gestiona solo las suyas.

Doce modulos backend: diez de negocio (`usuarios`, `productoras`, `eventos`, `ventas`, `pagos`,
`tickets`, `accesos`, `notificaciones`, `facturacion` con SOAP contra AFIP y `asistente` con IA) y dos de
infraestructura (`mensajeria`, el outbox, y `seguridad`). Spring Modulith verifica sus fronteras en el build y
las dependencias estan **declaradas** modulo por modulo. El grafo es aciclico: `ventas` depende de
`eventos`, `usuarios`, `tickets`, `pagos`, `notificaciones` y `mensajeria`; `eventos -> productoras -> usuarios`;
`pagos`, `facturacion`, `asistente` y `mensajeria` no dependen de otro modulo, y `tickets` solo de `mensajeria`. Ventas cobra a traves de `PagoService` (PAS-29): el checkout manda la tarjeta, el cobro
pasa por el Adapter REST real hacia la pasarela (mockeada), y si la confirmacion falla despues de
cobrar, el cobro se revierte. La compra ya emite un ticket con QR firmado por cada unidad adquirida.

La identidad de quien opera la resuelve **Spring Security** con **JWT** (PAS-33): `POST
/api/auth/login` devuelve un token HS256 de 2 h y cada request lo manda como
`Authorization: Bearer`. La sesion de seguridad es STATELESS:
ningun endpoint depende de un header propio para saber quien esta operando. La autorizacion
por rol es declarativa con `@PreAuthorize` en los controllers (ver [CLAUDE.md](CLAUDE.md) 4.11).

La app web (`frontend/`) integra identidad, productoras, cartelera/backoffice, carrito, checkout,
ordenes y visualizacion de los QR emitidos. Desde PAS-34 la app web inicia sesión con
`POST /api/auth/login` y envía el JWT como Bearer. Cuando recibe `401` por una sesión vencida,
vuelve a la pantalla de ingreso.

## Documentación para usuarios y prototipo

**Entrega final (30/11):** [informe final](docs/entrega-final/Passly_Informe_Final_Grupo2.pdf) (15 páginas + anexos,
con un diagrama de clases por patrón) y [manual de usuario](docs/entrega-final/Passly_Manual_de_Usuario_Grupo2.pdf),
los dos en LaTeX (`docs/entrega-final/latex/`, se regeneran con `bash docs/entrega-final/latex/compilar.sh`, solo
Docker). Además: [testing](docs/entrega-final/testing.md) y [declaración de IA](docs/entrega-final/declaracion-ia.md).

- [Manual de usuario](docs/manual-de-usuario.md): cómo comprar, organizar eventos y validar entradas, con capturas.
- [Documentación funcional](docs/funcional.md): historias de usuario y su estado real.
- [Prototipo navegable en Figma](https://www.figma.com/proto/aQFl7PEjpuIVy9DjmbPJ3W/Passly?node-id=4-3&starting-point-node-id=4%3A3)
  (flujos de comprador, organizador y validador).
- PDFs de la entrega del Checkpoint 2: [docs/entrega-c2/](docs/entrega-c2/).
- Segunda entrega del 16/11: [guion de la demo](docs/entrega-2/guion-demo.md) e
  [informe PDF](docs/entrega-2/informe-segunda-entrega.pdf).
- [Trazabilidad de historias](docs/trazabilidad.md) y [registro de feedback de diseño](docs/feedback-diseno.md).

## Levantar todo (un comando)

**Requisito único:** Docker (Docker Desktop en Windows y macOS) con Docker Compose v2. No hace
falta instalar Java, Maven ni Node.

**1. Crear el `.env`** en la raíz del repo, a partir de la plantilla:

```bash
cp .env.example .env
```

**2. Completar las cuatro variables obligatorias** de la sección 1 del `.env`. Cualquier valor
sirve, porque es un entorno local:

| Variable | Qué poner |
|---|---|
| `PASSLY_DB_PASSWORD` | Una contraseña cualquiera para la base local |
| `PASSLY_BROKER_PASSWORD` | Una contraseña cualquiera para el broker (también entra a la consola de Artemis, usuario `passly`) |
| `PASSLY_JWT_SECRET` | Un texto de **32 caracteres o más** (por ejemplo, `openssl rand -base64 48`) |
| `PASSLY_QR_SECRET` | Otro texto de **32 caracteres o más** |

Si falta alguna, `docker compose` no arranca y dice cuál es.

**3. Levantar:**

```bash
docker compose up --build
```

La primera vez tarda unos minutos, porque compila el backend y la web. Está listo cuando
`passly-web` aparece como *healthy* (`docker compose ps`).

**4. Entrar** a **http://localhost:3000**. El perfil `demo` ya cargó productoras, eventos y
estos usuarios, todos con la contraseña **`passly1234`**:

| Usuario | Rol | Para probar |
|---|---|---|
| `comprador@passly.test` | Comprador | Comprar entradas y ver los QR en *Mis órdenes* |
| `organizador@passly.test` | Organizador (dueño de Aurora) | Crear, editar, publicar y cancelar eventos |
| `organizador2@passly.test` | Organizador (otra productora) | Ver que no puede tocar los eventos de Aurora |
| `validador@passly.test` | Validador de Aurora | Validar entradas en *Validar entradas* |
| `admin@passly.test` | Administrador | Dar de alta usuarios con roles especiales |

Otras URLs:

| Qué | URL |
|---|---|
| App web | http://localhost:3000 |
| API REST (backend) | http://localhost:8080 (salud: `/actuator/health`) |
| Correos enviados (Mailpit) | http://localhost:8025 |
| Consola del broker (Artemis) | http://localhost:8161/console (usuario `passly`, clave `PASSLY_BROKER_PASSWORD`) |

Para apagar: `docker compose down`. Para empezar de cero, borrando la base y el broker:
`docker compose down -v`.

> Si ya tenías un volumen de Postgres de antes (creado con la clave `passly`), poné
> `PASSLY_DB_PASSWORD=passly` o recrealo con `docker compose down -v`: Postgres fija la clave
> la primera vez que se crea el volumen.

## Modo desarrollo (backend y web fuera de Docker)

Requisitos: Java 21, Maven (o el wrapper `./mvnw` incluido), Node 20+ y Docker. Con el `.env`
completo, se levanta solo la infraestructura y se corre el código desde el IDE:

```bash
# 1. Infraestructura (Postgres, Artemis y Mailpit)
docker compose up -d postgres artemis mailpit

# 2. Backend, con datos de demo
cd backend
./mvnw spring-boot:run -Dspring-boot.run.profiles=demo
```

`./mvnw` no lee el `.env`: sin variables de entorno, el backend usa los defaults de
`application.yml` (Postgres en `localhost:5433` con usuario y clave `passly`, Artemis en
`:61616`, Mailpit en `:1025`). Si en el `.env` pusiste otras claves para la base o el broker,
exportá `PASSLY_DB_PASSWORD` y `PASSLY_BROKER_PASSWORD` en la terminal antes de correr `./mvnw`
(ver la sección 3 de [.env.example](.env.example), que también explica cómo apuntar a Supabase).

Sin el perfil `demo`, la base arranca vacía.

### Base en Supabase (PAS-58)

La base del entorno desplegado está en Supabase (Postgres 17, región `us-west-2`). El backend no
cambia: solo cambian las tres variables `PASSLY_DB_*`.

- **Conexión: Session pooler, puerto 5432.** La "Direct connection" (`db.<ref>.supabase.co`)
  solo tiene IPv6 y no se alcanza desde una red sin IPv6 ni desde Railway. El 6543 (Transaction
  pooler) tampoco sirve: rompe los prepared statements de JPA.
- **El Data API de Supabase está apagado.** El frontend nunca le habla a la base: todo pasa por
  los componentes del backend.
- **Los esquemas se crean una vez** con `db/init/01-esquemas.sql`. Las tablas las crea Flyway en
  el primer arranque, igual que en local.
- **Las credenciales van en `.env.supabase`** (ignorado por git, como todo `.env.*`):

  ```bash
  # .env.supabase
  PASSLY_DB_URL=jdbc:postgresql://aws-0-us-west-2.pooler.supabase.com:5432/postgres?sslmode=require
  PASSLY_DB_USER=postgres.<ref-del-proyecto>
  PASSLY_DB_PASSWORD=<la del proyecto>
  ```

  Para correr el backend local contra Supabase:

  ```bash
  docker compose up -d artemis mailpit
  set -a; . ./.env; . ./.env.supabase; set +a
  cd backend && SPRING_PROFILES_ACTIVE=demo ./mvnw spring-boot:run
  ```

- **El backend desplegado tiene que estar en la misma región que la base** (Railway: US West).
  Cada request hace varias consultas. Desde Buenos Aires, cada viaje a Oregón suma unos 170 ms, y
  una consulta a la cartelera tarda alrededor de 1,3 s. Con el backend al lado de la base, esa
  latencia desaparece.

### Cambios de esquema (Flyway)

Las tablas las crea **Flyway** al arrancar el backend, desde
`backend/src/main/resources/db/migration/`. Hibernate solo valida (`ddl-auto: validate`).

- **Para agregar o cambiar una tabla o columna**, crear un archivo nuevo
  `V<siguiente número>__descripcion.sql` (por ejemplo, `V4__cambio_de_esquema.sql`) con el
  `ALTER` o el `CREATE` correspondiente.
- **Nunca editar una migración ya mergeada**: Flyway guarda el checksum de cada una y, si cambia, se
  niega a arrancar.
- Si una entidad tiene un campo sin su migración, el backend no arranca y el error dice qué
  columna falta.
- Una base creada antes del 28/11 (por Hibernate) se marca sola como V1 la primera vez. Si está
  muy desactualizada, recrearla con `docker compose down -v`.

## Levantar la app web

Requisito: Node 20+. Con el backend corriendo en `:8080` (paso anterior):

```bash
cd frontend
cp .env.example .env   # VITE_API_BASE_URL=http://localhost:8080 por default
npm install
npm run dev             # sirve en http://localhost:5173
```

El backend permite CORS desde `http://localhost:5173` por default
(`passly.web.origen` en `application.yml`, ver [CLAUDE.md](CLAUDE.md) 9) — si se corre la app
web en otro puerto u origen, hay que pisar esa property.

## Probar que anda

```bash
curl http://localhost:8080/actuator/health           # {"status":"UP"}
curl http://localhost:8080/api/productoras           # las dos productoras de demo
curl http://localhost:8080/api/eventos               # cartelera, cada evento con su organizador
curl "http://localhost:8080/api/eventos?productora=1" # solo las fiestas de Aurora
curl http://localhost:8080/actuator/modulith         # modelo de modulos detectado

# Login: canjea email + password por un JWT (necesita jq)
login() { curl -s -X POST http://localhost:8080/api/auth/login -H 'Content-Type: application/json' \
  -d "{\"email\":\"$1\",\"password\":\"passly1234\"}" | jq -r .token; }
OLGA=$(login organizador2@passly.test); OMAR=$(login organizador@passly.test)

# El corazon de la demo: Olga es de otra productora -> 403
curl -i -X POST http://localhost:8080/api/eventos/3/publicacion -H "Authorization: Bearer $OLGA"
# Omar es el dueno de Aurora -> 200
curl -i -X POST http://localhost:8080/api/eventos/3/publicacion -H "Authorization: Bearer $OMAR"
```

Guion completo de demo como archivos `.http` listos para la extension REST Client de VS Code
en [docs/http/](docs/http/), incluido
[06-aislamiento.http](docs/http/06-aislamiento.http): una productora no toca las fiestas de
otra.

## Correr los tests

[![CI](https://github.com/SimonForteza/Passly/actions/workflows/ci.yml/badge.svg)](https://github.com/SimonForteza/Passly/actions/workflows/ci.yml)

Los tests de integracion (`@SpringBootTest`) corren contra Postgres real, asi que primero hay
que levantar la base. Artemis no hace falta: el test de mensajeria trae su propio broker
embebido.

```bash
docker compose up -d
cd backend
./mvnw test
```

**Unitarios vs. integracion.** Los tests de `internal/negocio` (`VentaServiceImplTest`,
`ProductoraServiceImplTest`, `AccesoServiceImplTest`, `InvitacionServiceTest`, entre otros) son
JUnit 5 + Mockito puros: no levantan Spring ni tocan la base, y corren en milisegundos.

### Cobertura (JaCoCo)

```bash
cd backend
./mvnw clean verify
# abrir target/site/jacoco/index.html
```

Mide **solo la capa de negocio** (`*/internal/negocio/**`), que es lo que pide el umbral de la
cursada. Usar `clean`: JaCoCo acumula en `target/jacoco.exec` entre corridas y, sin limpiar, el
numero mezcla ejecuciones viejas. En CI el reporte se descarga como artefacto
`cobertura-negocio` de cada corrida del workflow
[CI](https://github.com/SimonForteza/Passly/actions/workflows/ci.yml). **El build falla** si la cobertura
de negocio baja de 80 % en lineas o 70 % en ramas (`jacoco:check` en `verify`), y el job `mutation`, si PIT
baja de 60 %.

Incluye `EstructuraDeModulosTest`, que verifica las fronteras entre modulos
(`ApplicationModules.verify()`), afirma la forma del grafo de dependencias y genera la
documentacion de la arquitectura desde el codigo en `target/spring-modulith-docs/`.

Para ver que las fronteras estan realmente verificadas y no solo documentadas: comentar la
anotacion `@ApplicationModule` de cualquier `package-info.java` y volver a correr los tests.
Falla con `Module 'eventos' depends on ... Allowed targets: none`.

## Nota para Windows: certificados y timezone

- Si Maven falla resolviendo plugins con `PKIX path building failed`, es un antivirus haciendo
  inspeccion TLS (Norton, en este equipo) cuyo certificado raiz el JDK no reconoce por defecto
  aunque Windows si. Se soluciona importando ese certificado al truststore de Java.
- La JVM esta fijada a `-Duser.timezone=UTC` en `pom.xml` (ver el comentario ahi): en Windows,
  Java reporta el timezone del sistema como `America/Buenos_Aires`, un alias que la imagen
  oficial de Postgres no reconoce (solo tiene `America/Argentina/Buenos_Aires`), y la conexion
  JDBC fallaba con `FATAL: invalid value for parameter "TimeZone"`.

## Mensajería (PAS-32, PAS-50, PAS-51 y PAS-41)

`docker compose up` levanta, entre otros, ActiveMQ Artemis. Consola: http://localhost:8161/console,
usuario `passly` y la clave `PASSLY_BROKER_PASSWORD` de tu `.env`. La cola durable `orden.pagada`
consulta al mock SOAP de AFIP por cada compra confirmada. La factura queda `AUTORIZADA` con CAE
o `RECHAZADA` con el motivo fiscal. Artemis reintenta los fallos técnicos y envía a `DLQ` los mensajes
que agotan los intentos.

El mock sirve el WSDL en `https://localhost:8088/afip?wsdl`. Compose genera un certificado de
demo y entrega solamente su parte pública al backend. Si corrés el backend fuera de Compose,
copiá el certificado con `docker compose cp afip-mock:/run/afip-trust/afip.pem ./afip-demo.pem`
y configurá `PASSLY_AFIP_CERTIFICADO=file:<ruta-absoluta>/afip-demo.pem`.
El mock admite los modos
`normal`, `negocio`, `tecnico` y `lento` mediante `AFIP_MOCK_MODO`.
Para aplicar un cambio de modo, ejecutar `docker compose up -d afip-mock`.
Flyway crea el esquema `facturacion` y sus tablas al arrancar.
Guion de outbox, suscripciones durables, correos, duplicados y DLQ: [docs/mensajeria.md](docs/mensajeria.md).

## Productoras, invitaciones y compras invitadas

Cualquier persona puede empezar desde **Organizar eventos → Crear mi productora**. Después de ingresar o registrarse, completa el nombre y llega al resumen de su productora, con accesos para preparar el primer evento e invitar al equipo. Quien ya tiene membresías entra por **Panel de organización**; **Crear otra productora** queda dentro de ese panel. El dueño envía invitaciones desde **Equipo**; el invitado usa el mismo email y acepta durante los siete días de vigencia.

Guardar un evento abre su gestión como borrador. La publicación requiere revisar sus datos y confirmar que quedará a la venta. Guion manual y comprobaciones: [Correcciones de los recorridos UX](docs/correcciones-ux-flujos.md).

Los correos quedan en una cola persistente con reintentos. En desarrollo, `docker compose up -d` también levanta Mailpit: su panel está en http://localhost:8025 y el SMTP escucha en `localhost:1025`. Para SMTP real, completar las variables `PASSLY_SMTP_*` en `.env`; no guardar credenciales en el repositorio.

Desde el evento, se puede agregar al carrito sin sesión y pagar como invitado con la tarjeta de prueba vigente. Usa el mismo `ServicioDePagos` que la compra autenticada; los datos de tarjeta solo viven en memoria mientras se completa el formulario. La orden y los QR se consultan desde el enlace privado enviado por email; si se pierde, la pantalla `/orden-invitado` permite emitir uno nuevo con el número de orden y el email de compra. El enlace se invalida al solicitar otro.

La migración aditiva de octubre forma parte de la migración inicial de Flyway (`V1__esquema_inicial.sql`).

## Asistente de IA (PAS-57)

Al crear un evento, o al editar un borrador, el botón **Sugerir descripción con IA** propone un
texto que el organizador revisa antes de usar. El backend le habla a `ia-gateway/`, un servicio
Node interno que es el único que conoce la API key.

**La key es opcional.** Sin `PASSLY_IA_API_KEY` en el `.env`, el asistente responde "no
disponible" con un mensaje amable y el resto funciona igual. Detalle, seguridad y casos de prueba
en [docs/ia.md](docs/ia.md).

## Control de acceso (PAS-31)

Los usuarios VALIDADOR y ORGANIZADOR tienen **Validar entradas** en el menu. Vera, del perfil demo,
valida entradas de Aurora. La ruta `/validar` permite camara o ingreso manual, con uso unico bajo
concurrencia. La camara necesita HTTPS o localhost. Guion: [docs/accesos.md](docs/accesos.md).
Flyway crea las tablas al arrancar; en una base vieja creada por Hibernate marca la línea base sin borrar datos.

## Despliegue

- [Web de demostración en Railway](https://web-production-1548baed.up.railway.app)
- [API de demostración · cartelera](https://web-production-1548baed.up.railway.app/api/eventos)

La app validadora se conecta sola a ese origen HTTPS: solo pide email y contraseña.

**Alcance del despliegue:** web, backend, Artemis, mock de AFIP y SMTP de prueba en Railway; base en
Supabase. Detalle en la [guía de despliegue](docs/despliegue.md).

Ver la [guía de despliegue](docs/despliegue.md) para Railway, Supabase, Vercel y el validador móvil.
