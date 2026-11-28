# Passly: documento de testing

**Clase 15, Grupo `<N>`.** Desarrollo de Aplicaciones II, UADE, 2.º cuatrimestre 2026.
**QA designado:** Simón Forteza. **Equipo:** Simón Forteza, Federico (FedeTor), Juan Segundo Addamo y Lucio Dillon.
**Corte:** 28/11/2026, rama `develop`, commit `b734c9f`, [CI en verde](https://github.com/SimonForteza/Passly/actions/runs/46182358711).

Este documento sigue la estructura de ISO/IEC/IEEE 29119-3 y tiene 8 partes: plan, trazabilidad, casos,
ejecución, defectos, seguridad, IA y lecciones aprendidas.

> **Partes pendientes**, marcadas con 🟡 en el texto:
> - Partes 2 y 3: trazabilidad y casos (issue [17/22]).
> - Parte 6: informe de seguridad (issue [14/22]).
> - Parte 7: declaración de uso de IA (issue [20/22]).
> - Parte 4: resultados de k6 y captura del Quality Gate.
>
> Antes de exportar a PDF, borrar este recuadro.

---

## 1. Plan y estrategia de pruebas

### 1.1 Objetivo

Demostrar con evidencia reproducible que los cinco recorridos del producto funcionan de punta a
punta: publicar un evento, llegar por link, ver la cartelera, comprar con pago y QR, y validar en
la puerta. Además, que las reglas que no se pueden romper se cumplen:
- no se cobra dos veces;
- no se vende un evento que no está a la venta;
- un QR se usa una sola vez;
- nadie opera sobre una productora ajena;
- no hay secretos en el repositorio.

### 1.2 Alcance

| Dentro del alcance | Fuera del alcance (y por qué) |
|---|---|
| Backend: los 10 módulos (9 de negocio y `seguridad`) y sus contratos REST y JMS | Pasarela de pago real y AFIP real: se prueban contra mocks HTTP y SOAP que corren en el mismo proceso (ADR-004) |
| Reglas de dominio: patrón State del evento, cupo, carrito stateful, uso único del QR | Proveedor de IA real en CI: se prueba con un proveedor simulado. Los casos EV-01 a EV-05 se corren a mano con key (parte 7) |
| Seguridad: JWT, autorización por rol y por membresía, 401/403/404 | Compatibilidad entre navegadores: se prueba en Chrome y en un viewport de 360 px |
| Mensajería: cola `orden.pagada`, DLQ, idempotencia de la factura | App móvil del validador: prueba manual en Android (APK). Usa los mismos 4 endpoints que la web |
| Gateway de IA (Node) y su integración con el backend | Carga sostenida en producción: k6 se corre contra el entorno desplegado y no en CI |
| Web: lint y build en CI, flujos E2E manuales con el guion de demo | |

### 1.3 Niveles y tipos de prueba

| Nivel | Qué cubre | Herramienta | Dónde corre |
|---|---|---|---|
| **Unitario** | Reglas de negocio y de dominio aisladas, con dependencias mockeadas: matriz de estados del evento, validadores, servicios | JUnit 5 + Mockito | CI, job `backend` |
| **Integración** | Cada módulo con Spring real, Postgres real y JWT real: transacciones, rollbacks, 401/403/404/409, ProblemDetail, concurrencia del QR | `@SpringBootTest` + Postgres 17 (service container) | CI, job `backend` |
| **Arquitectura** | Fronteras entre módulos y dependencias permitidas. Si un módulo toca los internos de otro, el build falla | Spring Modulith `verify()` | CI, jobs `backend` y `modulith-boundaries` |
| **Contrato** | Contratos HTTP con externos: pasarela de pago, gateway de IA (timeouts, 429, 5xx) | Servidores HTTP reales en el test (mock de la pasarela, `HttpServer` del JDK) | CI |
| **Mutación** | Que los tests detecten cambios en el código y no solo lo recorran | PIT 1.22 | CI, job `mutation` |
| **Gateway de IA** | Prompt, rate limit, timeouts, logs sin contenido | `node --test` | CI, job `ia-gateway` |
| **E2E** | Recorridos completos en la web y la app móvil: compra, QR, validación | Manual con guion (`docs/entrega-2/guion-demo.md`) y colecciones `.http` | Local (`docker compose up`) y entorno desplegado |
| **No funcional: rendimiento** | p95 < 500 ms en cartelera y compra | k6 🟡 | Entorno desplegado |
| **No funcional: seguridad** | Secretos, dependencias vulnerables, análisis estático | gitleaks, Trivy, SonarCloud | CI y SonarCloud |

### 1.4 Entornos y datos de prueba

| Entorno | Base | Para qué |
|---|---|---|
| **CI (GitHub Actions)** | Postgres 17 efímero, con esquemas de `db/init` y tablas de Flyway | Toda la suite automática, en cada push y PR a `main` y `develop` |
| **Local, un comando** | `docker compose up`: Postgres, Artemis, Mailpit, gateway de IA, backend y web | Condición G1 y demo. Verificado en un clon limpio: unos 4 min de build y 46 s de arranque |
| **Desplegado** | Supabase (Postgres 17, us-west-2, session pooler en el 5432) y Railway | Demo pública y k6. Flyway V1 aplicada y flujo de compra verificado el 28/11 |

**Datos:**
- **Perfil `demo`** (idempotente): 2 productoras, eventos en los 3 estados y 5 usuarios, uno por rol, con clave `passly1234`.
- **Tarjetas de prueba de la pasarela mock:** `4242…` se aprueba y la tarjeta de rechazo da 402.
- **Tests de integración:** cada uno crea sus propios datos con emails únicos, así que no dependen del orden.

### 1.5 Criterios de entrada y de salida

**Entrada** (para empezar a probar un cambio):
- el código compila y la rama está actualizada con `develop`;
- el issue de Linear tiene criterios de aceptación ("Cómo se demuestra").

**Salida** (para mergear o entregar):

| Criterio | Umbral | Lo controla |
|---|---|---|
| Tests en verde | 100 %, sin tests deshabilitados ni inestables | CI |
| Cobertura de la capa de negocio (`*/internal/negocio`) | ≥ 80 % de líneas y ≥ 70 % de ramas | JaCoCo `check`: falla el build |
| Mutation score | ≥ 60 % | PIT `mutationThreshold`: falla el build |
| Fronteras de módulos | 0 violaciones | Modulith: falla el build |
| Secretos en todo el historial | 0 | gitleaks: falla el build |
| Dependencias con CVE altas o críticas que tengan corrección | 0 | Trivy: falla el build |
| Quality Gate de SonarCloud | Passed | SonarCloud (check del PR) |
| Defectos críticos o altos abiertos | 0 | Registro de defectos (parte 5) |

### 1.6 Matriz de riesgos (probabilidad × impacto)

Escala de 1 (bajo) a 3 (alto). **Exposición = P × I.** Ordenada de mayor a menor.

| # | Riesgo | P | I | Exp. | Mitigación en el diseño | Test que lo cubre |
|---|---|---|---|---|---|---|
| R1 | Se cobra y la compra no se confirma (falla después del cobro) | 2 | 3 | **6** | El cobro va fuera de la transacción; si la confirmación falla, se compensa con `revertir` | `ConfirmarCompraTest` (rollback de 2 líneas, compensación del cobro) |
| R2 | Sobreventa por compras concurrentes | 2 | 3 | **6** | `@Version` en `TipoEntrada`, descuento ordenado por id, todo en una sola transacción | `DescuentoDeCupoTest`, `EfectosDeLasOperacionesDeEventoTest` (bordes de cupo) |
| R3 | Un QR se usa dos veces (dos validadores a la vez) | 2 | 3 | **6** | `UPDATE` condicional EMITIDO→USADO, atómico | `AccesosIntegrationTest` (concurrencia: un VALIDO y un YA_USADO) |
| R4 | Venta de un evento en borrador o cancelado (DEF-001) | 2 | 3 | **6** | State `admiteVentas()`, chequeo antes de cobrar y `descontarCupo` como última barrera | `ConfirmarCompraTest`, `AltasInvitadosIntegrationTest`, `MatrizDeEstadosDeEventoTest` |
| R5 | Un organizador opera sobre la productora de otro | 2 | 3 | **6** | `@PreAuthorize` por rol y `puedeGestionarEventos` por membresía | `AutorizacionPorRolTest`, `CancelacionDeEventoTest` (403), `.http` 06 (aislamiento) |
| R6 | Token JWT adulterado, vencido o con `alg: none` aceptado | 1 | 3 | 3 | Resource server con HS256 fijo, emisor y vencimiento | `AutenticacionJwtTest` (7 casos) |
| R7 | QR falsificado | 1 | 3 | 3 | Firma HMAC-SHA256 con clave del entorno | `TicketServiceTest`, `GeneradorDeQrTest`, `AccesosIntegrationTest` (INVALIDO) |
| R8 | Factura duplicada o perdida (JMS) | 2 | 2 | 4 | Cola P2P, restricción única + `INSERT ON CONFLICT` y DLQ | `MensajeriaIntegrationTest` |
| R9 | Secreto commiteado (G6) | 2 | 3 | **6** | `.env` en `.gitignore`, arranque que corta si falta una variable | gitleaks sobre todo el historial en CI |
| R10 | Dependencia con CVE explotable (DEF-005) | 2 | 3 | **6** | Versiones de parche al día | Trivy sobre el jar y los lockfiles en CI |
| R11 | Prompt injection o salida insegura del asistente de IA | 2 | 2 | 4 | Datos delimitados y neutralizados, validador de salida, módulo sin acceso a datos | `ValidadorDeDescripcionTest`, `gateway.test.mjs` (IA-06 a IA-11) |
| R12 | Proveedor externo lento o caído (pago, IA, AFIP) que cuelga el sistema | 2 | 2 | 4 | Timeouts (5 s), fallback con mensaje amable, factura por cola | `GatewayDeIaTest` (timeout real), `AsistenteIntegrationTest` (503 en < 6 s) |
| R13 | El carrito de un usuario visible para otro (cookie reutilizada) | 1 | 2 | 2 | El carrito guarda su dueño y responde 409 si no coincide | `CarritoDeCompraTest` |
| R14 | Esquema de la base desalineado con las entidades | 2 | 2 | 4 | Flyway con `ddl-auto: validate`: el backend no arranca si falta una columna | Toda la suite de integración arranca sobre Flyway |
| R15 | Rendimiento: p95 > 500 ms | 2 | 2 | 4 | Backend y base en la misma región; portada en tabla aparte de la cartelera | k6 🟡 |

---

## 2. Matriz de trazabilidad 🟡

> **A completar en el issue [17/22].** Partir de `docs/trazabilidad.md` (HU-01 a HU-14 con sus
> issues) y agregar por cada criterio de aceptación: **id del caso → test o `.http` que lo
> ejecuta → resultado**.

| Historia | Criterio | Caso | Test / evidencia | Resultado |
|---|---|---|---|---|
| HU-03 Pagar y recibir QR | Una compra confirmada emite un ticket por entrada | CP-xx | `ConfirmarCompraTest` | ✅ |
| … | | | | |

---

## 3. Especificación de casos de prueba 🟡

> **A completar en el issue [17/22].** Requisito: **al menos 40 % negativos o de borde.**
> Formato por caso: id, historia, tipo (positivo, negativo o borde), precondición, pasos o datos,
> resultado esperado, test que lo automatiza.
>
> Para arrancar, los casos negativos ya automatizados más claros son:
> - 401, 403 y 404 de `AutorizacionPorRolTest`, `DetalleDeEventoTest` y `CancelacionDeEventoTest`;
> - los 409 de la matriz de estados;
> - los 7 casos de JWT de `AutenticacionJwtTest`;
> - INVALIDO, OTRO_EVENTO y YA_USADO de Accesos;
> - 402 y 503 de Pagos;
> - los casos IA-01 a IA-12 de `docs/ia.md`.

---

## 4. Informe de ejecución

Corrida de referencia: [CI #46182358711](https://github.com/SimonForteza/Passly/actions/runs/46182358711)
sobre `b734c9f` (28/11/2026). Los 5 jobs terminaron en verde.

### 4.1 Totales por nivel

| Nivel | Ejecutados | Pasados | Fallados | Bloqueados u omitidos |
|---|---|---|---|---|
| Unitario (backend) | 181 | 181 | 0 | 0 |
| Integración y arquitectura (backend) | 95 | 95 | 0 | 0 |
| Gateway de IA (`node --test`) | 16 | 16 | 0 | 0 |
| **Total automatizado** | **292** | **292** | **0** | **0** |
| E2E manual (guion de demo, G1 en un clon limpio) | 1 recorrido completo | ✅ | — | — |

**Tests inestables:** 0. DEF-002 se corrigió y se verificó con 2000 lecturas sin fallas y 5 corridas del CI en verde.

### 4.2 Cobertura y mutación

| Métrica | Valor | Umbral |
|---|---|---|
| Cobertura de líneas, capa de negocio (JaCoCo) | **96,9 %** | 80 % |
| Cobertura de ramas, capa de negocio (JaCoCo) | **85,3 %** | 70 % |
| Mutation score (PIT, negocio y dominio de eventos) | **65 %** | 60 % |
| Fuerza de los tests (PIT: mutantes cubiertos que mueren) | 92 % | — |

PIT pasó de 36 % a 65 % al sumar los unitarios de negocio. Así se encontró DEF-004.

### 4.3 Tiempos del pipeline

Los jobs corren en paralelo. **Tiempo total de pared: alrededor de 2 min 15 s.**

| Job | Duración |
|---|---|
| Backend: tests, cobertura con umbral y Trivy del jar | 120 s |
| Mutation testing (PIT) | 132 s |
| Seguridad: gitleaks en todo el historial y Trivy de lockfiles | 18 s |
| Frontend: lint y build | 12 s |
| Gateway de IA | 6 s |

### 4.4 Rendimiento (k6) 🟡

> Completar con la corrida contra el entorno desplegado: script, VUs, duración, **p95** de
> cartelera, detalle y compra, y tasa de errores. Meta: **p95 < 500 ms**.
>
> Nota del 28/11: con el backend en Buenos Aires y la base en Oregón, la cartelera tarda
> alrededor de 1,3 s. Por eso el backend se despliega en US West, al lado de la base.

### 4.5 Análisis estático (SonarCloud) 🟡

> Pegar la **captura del Quality Gate** del proyecto `SimonForteza_Passly`.
>
> Estado al 28/11: las 2 vulnerabilidades `S5332` (URL `http://` de la red local en la app móvil)
> se revisaron y quedaron **Accepted**, con justificación. Queda 1 abierta (`S6505`), que ya está
> corregida en `develop` y se cierra al mergear a `main`.

---

## 5. Registro de defectos

Fuente: `docs/defectos.md`. Severidad: crítica (plata, datos o seguridad), alta (un recorrido no funciona), media
(funciona con un rodeo) o baja (cosmético). Prioridad: P1 (bloquea la entrega) a P3.

| Id | Linear | Severidad | Prioridad | Resumen | Esperado vs. obtenido | Detección | Estado | Causa raíz |
|---|---|---|---|---|---|---|---|---|
| DEF-001 | [PAS-37](https://linear.app/passly/issue/PAS-37) | Crítica | P1 | Se podía comprar un evento en borrador o cancelado | **Esperado:** 409 sin cobrar. **Obtenido:** se agregaba al carrito y se cobraba antes de que Eventos rechazara el descuento | Revisión de código (PAS-25) | Cerrado | Ventas confiaba en que Eventos rechazara dentro de la transacción, que corre **después** del cobro. No había chequeo de estado antes de cobrar |
| DEF-002 | PAS-49 | Baja | P2 | Tests de QR inestables (`NotFoundException`) | **Esperado:** 0 tests inestables. **Obtenido:** cerca de 3 % de las corridas fallaban | CI de `develop` | Cerrado | El detector genérico de ZXing no encuentra el patrón en cerca de 0,6 % de los QR sintéticos. Se usa `PURE_BARCODE` |
| DEF-003 | [PAS-48](https://linear.app/passly/issue/PAS-48) | Alta | P1 | El índice único `lower(email)` no se creaba en bases nuevas | **Esperado:** la base rechaza `Ana@x` y `ana@x`. **Obtenido:** dos cuentas posibles ante altas concurrentes | `pg_dump` al pasar a Flyway | Cerrado | El script de migración corría antes de que Hibernate creara la tabla y se salteaba solo |
| DEF-004 | [PAS-49](https://linear.app/passly/issue/PAS-49) | Media | P2 | Los tests del patrón State no verificaban el efecto de cada operación | **Esperado:** romper `editarDatos` pone la suite en rojo. **Obtenido:** seguía en verde | PIT (9 mutantes vivos) | Cerrado | Los tests afirmaban "se permite", no "hace lo que dice" |
| DEF-005 | [PAS-49](https://linear.app/passly/issue/PAS-49) | Crítica | P1 | Tomcat 11.0.24 (4 CVE críticas) y Jackson 3.1.5 (5 altas) | **Esperado:** 0 CVE altas o críticas. **Obtenido:** 9 | Trivy sobre el jar | Cerrado | Versión de parche de Spring Boot desactualizada. Se pasó a 4.1.3 |

**Pasos para reproducir y evidencia** de cada uno: `docs/defectos.md` y el issue de Linear.
DEF-001 se reproduce con `docs/http/14-compra-fuera-de-venta.http`.

**Abiertos: 0.** Críticos o altos abiertos: 0.

---

## 6. Informe de seguridad 🟡

> **A completar en el issue [14/22].** Incluir:
> - **SAST:** SonarCloud, issues de seguridad y hotspots revisados.
> - **SCA:** Trivy, 0 CVE altas o críticas en el jar, `frontend` y `app-validador`.
> - **Secretos:** gitleaks sobre todo el historial (0 hallazgos; 4 falsos positivos justificados en `.gitleaksignore`).
> - **OWASP API Top 10:** BOLA/IDOR (404 en órdenes y borradores ajenos), BFLA (`@PreAuthorize`), autenticación rota (casos JWT), consumo de recursos (413 de la portada, 429 del asistente).
> - **Pruebas manuales:** las que quedan, con su resultado (`docs/http/07-seguridad.http`).

---

## 7. Declaración y plan de IA

### 7.1 Funcionalidad de IA del producto

Es el asistente que sugiere la descripción de un evento, a través de un gateway propio. Detalle completo en
[`docs/ia.md`](../ia.md).

- **Plan de pruebas automatizadas** (corren en CI, sin proveedor real): IA-01 a IA-12.
  - Sin key → 503 amable en < 1 s.
  - Gateway caído → 503 en < 6 s.
  - Proveedor lento → corte a 4,5 s y 5 s.
  - Rate limit → 429 con `Retry-After`.
  - Comprador o anónimo → 403 o 401.
  - Prompt injection indirecta.
  - Salida con URL o email, eco del prompt, fuera de dominio o largo excesivo → se descarta.
  - Logs sin contenido.
  - Error del proveedor → 502 sin reenviar el cuerpo.
- **Plan de evaluación con modelo real:** EV-01 a EV-05, con criterio de aprobación medible. Se corren a mano con
  `PASSLY_IA_API_KEY` cargada. 🟡 Registrar el resultado acá cuando haya key.
- **OWASP Top 10 para LLM:** LLM01 (injection), LLM02 y LLM07 (fuga de datos y del prompt), LLM05
  (salida insegura) y LLM10 (consumo sin límite). Cada uno con su control y su test en `docs/ia.md`.

### 7.2 Uso de IA en el desarrollo 🟡

> **A completar en el issue [20/22].** Qué herramientas usó cada integrante, para qué, cómo se
> revisó lo generado (tests, revisión de código, CI) y qué no se delegó.

---

## 8. Lecciones aprendidas

Tres defectos que llegaron tarde: por qué no los vimos antes y qué prueba los habría atrapado.

### 8.1 DEF-001: compra de eventos que no están a la venta

- **Cuándo apareció:** se encontró en una revisión de código de PAS-25 y se corrigió recién en PAS-37, semanas después.
- **Por qué no se vio antes:** los tests de Ventas siempre usaban eventos publicados. Nadie probó
  "comprar algo que no se puede comprar". Se probó el camino feliz de cada módulo, pero no las
  combinaciones de estados entre módulos.
- **Qué lo habría atrapado:** un caso negativo por cada estado del evento en el flujo de compra.
  Es decir, derivar casos de la **matriz de estados** (State) cruzada con las operaciones de
  *otro* módulo. Ahora existe en `ConfirmarCompraTest`.

### 8.2 El backend recibía 401 de su propio mock de pagos

- **Cuándo apareció:** en PAS-29, al conectar Ventas con el `ServicioDePagos` real.
- **Por qué no se vio antes:** `PagoController` solo se había probado con `curl` (una persona
  autenticada), y `PagoServiceImpl` nunca corrió en un test con un puerto HTTP real. La llamada
  saliente al mock pasaba por el filtro de seguridad general, que exigía token.
- **Qué lo habría atrapado:** un **test de integración con servidor real**
  (`webEnvironment = DEFINED_PORT`) desde el primer día del Adapter. Lo que importa es el
  protocolo, no la llamada Java. Hoy `ConfirmarCompraTest` corre así.

### 8.3 DEF-003: el índice único de email no existía en bases nuevas

- **Cuándo apareció:** el 28/11, al pasar a Flyway. Había estado oculto desde el 18/10.
- **Por qué no se vio antes:** el script se salteaba solo con un `IF` cuando la tabla no existía, y
  las bases de desarrollo ya tenían la tabla. El servicio también validaba el email, así que
  ningún test funcional fallaba.
- **Qué lo habría atrapado:** un test que verifique la **restricción en la base**, insertando
  directo dos emails que difieren en mayúsculas, sobre una **base creada de cero en CI**. Desde
  PAS-48, Flyway crea el esquema desde cero en cada corrida del CI.

**Patrón común:** los tres defectos vivían en un **borde entre dos piezas**: dos módulos,
el backend y su mock, el script y Hibernate. Los tests unitarios de cada pieza estaban bien. La
lección para el plan es que cada integración necesita al menos un test que la ejercite de verdad.

---

## Links

| Recurso | URL |
|---|---|
| Repositorio | https://github.com/SimonForteza/Passly |
| CI (corrida de referencia) | https://github.com/SimonForteza/Passly/actions/runs/46182358711 |
| Linear (tablero, QA: Simón Forteza) | https://linear.app/passly |
| SonarCloud | https://sonarcloud.io/project/overview?id=SimonForteza_Passly |
| Colecciones de requests | `docs/http/` (REST Client, 15 archivos) |
| Reportes (cobertura, PIT, surefire, gitleaks) | Artefactos de la corrida del CI de arriba |
| Registro de defectos | `docs/defectos.md` |
| Funcionalidad de IA | `docs/ia.md` |
