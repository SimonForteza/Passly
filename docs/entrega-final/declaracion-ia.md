# Passly: declaración de uso de inteligencia artificial

**Desarrollo de Aplicaciones II, UADE, 2.º cuatrimestre 2026.** Corte: 30/11/2026.
Condición G8 de la entrega final: secciones 8.1 (uso de IA en el desarrollo) y 8.2 (plan de IA).
La funcionalidad de IA **del producto** (el asistente de descripciones) se documenta aparte, en
[`docs/ia.md`](../ia.md) y en el [ADR-013](../adr/ADR-013-ia-con-gateway-propio.md).

> **Estado (30/11):** completa para los cuatro integrantes. Las secciones de Juan y Federico se
> redactaron con lo que muestra el repositorio (commits, PR y su descripción); los prompts son
> paráfrasis del tipo de pedido que hacía cada uno, no citas textuales.

## Resumen

| Integrante | Herramienta | Evidencia en el repositorio |
|---|---|---|
| Lucio Dillon | Claude Code 2.1.332 (CLI), con Claude Sonnet 5.5, Claude Opus 5.5 y antes Claude Sonnet 5 | 28 commits con `Co-Authored-By: Claude …`; 6 PR con la nota "Generated with Claude Code" |
| Simón Forteza | Claude Code, con Claude Sonnet 5 y Claude Opus 5.5 | 41 commits coautorados; 12 PR con la nota de Claude Code |
| Juan Segundo Addamo | Claude Code | 50 commits y 14 PR (PAS-6, 25, 26, 33, 34, 52, 53, 54, 61, 62, 86 y 87) |
| Federico Torcini | Codex (OpenAI) | 27 commits y 17 PR, la mayoría desde ramas `codex/…` (PAS-10, 11, 16, 20, 31, 32, 39, 40 y 60, y los PR del 30/11) |

En todos los casos **la IA propone y el integrante decide**: cada cambio entra por un PR revisado y
mergeado por una persona, y pasa por el CI (tests, cobertura, mutation testing, Newman, Playwright,
gitleaks, Trivy, SonarCloud y ZAP).

---

## 8.1 Uso de IA en el desarrollo

### Lucio Dillon: Claude Code

**Herramienta y versión.** Claude Code 2.1.332, la CLI de Anthropic, en la terminal y sobre el
repositorio. Modelos: Claude Sonnet 5.5 y Claude Opus 5.5 (Claude Sonnet 5 en commits anteriores).
Con acceso a Git, GitHub (`gh`), Linear (MCP) y Docker de la máquina.

**Para qué se usó.** Para las tareas PAS-55 a PAS-65 del 29/11:

- PAS-55: historias de usuario en Gherkin, matriz de trazabilidad, especificación de casos y tests
  para los huecos.
- PAS-56: temas visuales (Normal, Oscuro y Claro) con su test de contraste.
- PAS-63: la colección de Postman con Newman en el CI.
- PAS-64: la prueba de carga con k6 y las mediciones con Lighthouse y axe.
- PAS-65: este documento, el documento técnico, los ADR 010 a 014, el manual y las integraciones.
- En el camino, la corrección de los defectos que encontraron esas tareas (DEF-006 a DEF-011).

**Cómo se trabajó.** Para cada issue, la IA leía el issue de Linear y el código, y presentaba un
**plan** que el integrante aprobaba o corregía antes de cualquier cambio. Después implementaba en
una rama, corría las pruebas y abría el PR. El merge lo hacía siempre el integrante.

**Prompts representativos** (textuales):

- *"ok, el pr 54 esta mergeado en develop. hay que hacer el issue pas 55 del linear. […] lee los md
  de la documentacion del proyecto y lo que sea necesario para que entiendas como es el flujo. suele
  ser crear una branch para el issue y mergear (ahora en develop)"*
- *"arregla esos errores, el timeout de facturacion seguro fue por el internet"*
- *"si, arreglalo y registralo dentro de este PR"* (sobre el texto desactualizado del diálogo de
  cancelación, DEF-009).

**Qué se aceptó.** Los tests nuevos, la colección de API, los scripts de medición y la mayor parte
de la documentación, después de revisar el diff y ver el CI en verde.

**Qué se descartó o decidió el integrante:**

- Las **prioridades MoSCoW** y la **definición de los tres temas** se tomaron de las opciones que
  propuso la IA, pero las eligió el integrante.
- La IA propuso medir k6 contra el sistema local; el integrante lo aprobó después de que se le
  explicara por qué Railway no servía para ese umbral.
- La prueba de la app móvil quedó **pendiente** por decisión del integrante, en lugar de instalar el
  Android SDK.
- La **hipótesis del integrante** de que el timeout de facturación era la red se descartó con
  evidencia: el log del CI mostraba el circuit breaker de AFIP abierto (DEF-008).

**Cómo se verificó.** Corriendo cada cosa y no solo leyéndola: la suite del backend contra un
Postgres real, los E2E de Playwright, Newman, k6 y Lighthouse contra la app levantada en local, y
el CI completo de cada PR. Un resultado de la matriz de trazabilidad solo se marcó "PASÓ" cuando el
test figuraba como aprobado en los reportes de una corrida del CI. Las capturas del manual y de los
temas se revisaron una por una.

**Casos en que la IA se equivocó:**

1. **Un JWT quedó en un archivo versionado.** El resumen de k6 que generó la IA guardaba los datos
   del `setup`, incluido el token del validador. Lo detectó **gitleaks** en el CI del PR #58. Se
   corrigió el script para no guardar esos datos y se reescribió la rama para sacar el token del
   historial. El token era local y ya estaba vencido, pero el error era real: la IA no revisó qué
   contenía el archivo antes de commitearlo.
2. **Un criterio de aceptación incorrecto.** Para el carrito vencido, la IA escribió que pagar daba
   **409**. Al ejecutar el caso en la app respondió **422**, porque a los 5 minutos el contenedor ya
   había cerrado la sesión. El criterio se corrigió antes de publicarlo.
3. **Un test que no funcionaba con el build de producción.** El test de contraste de los temas leía
   los colores como texto del CSS y fallaba en el CI, porque el build minifica `#000000` a `#000`.
   Se cambió para leer el color que resuelve el navegador.
4. **Una acción fuera de lo acordado.** Estando en "modo plan", que solo permite leer, la IA
   actualizó la rama `develop` local con un `git merge --ff-only`. No hubo daño (era un avance
   rápido sin conflictos), pero no debía modificar nada antes de que el plan se aprobara. Se
   declaró en el resumen de esa tarea.

### Simón Forteza: Claude Code

**Evidencia en Git:** 41 commits coautorados (18 con Claude Sonnet 5 y 23 con Claude Opus 5.5) y 12
PR con la nota de Claude Code: PAS-8 (ventas, en dos PR), PAS-27 (diagrama SOA), PAS-28
(documentación funcional), PAS-37 (DEF-001), PAS-38 (tests unitarios), PAS-44/45, PAS-46, PAS-47
(portada), PAS-48 (build en un comando), los patrones de la clase 12 y la app móvil.

| Ítem | Simón Forteza |
|---|---|
| Versión de la herramienta | Claude Code 2.1.332 (CLI), con Claude Opus 5.5; antes, Claude Sonnet 5 |
| Para qué la usó | Implementar issues de punta a punta: build en un comando y Flyway (PAS-48), CI de calidad con PIT, umbrales y gitleaks (PAS-49), asistente de IA con gateway (PAS-57), Supabase (PAS-58) y el documento de testing (PAS-67). El 30/11, un chequeo global contra los criterios de la cátedra, que encontró las pruebas de contrato faltantes (Schemathesis y WSDL) y los defectos DEF-012, DEF-013 y DEF-015 a DEF-018. También para cargar issues y comentarios en Linear |
| Un prompt representativo | "Haz el chequeo COMPLETO y GLOBAL DEL PROYECTO. INCLUYENDO TODOS LOS ASPECTOS PARA QUE OBTENGAMOS EL 10." La IA armó un plan contra el PDF de criterios (G1 a G9 y ejes A a E), y Simón lo aprobó antes de que tocara el código |
| Qué aceptó y qué descartó | Aceptó cada arreglo con un test que fallaba antes y pasaba después (DEF-013, límite de login por IP, XXE, AFIP lento). Descartó sacar la cola serial del frontend, aunque ya no hacía falta tras DEF-013: no aportaba y agregaba riesgo justo antes de la entrega. El borrado de volúmenes de Docker lo frenó el modo automático y lo ejecutó Simón a mano |
| Cómo lo verificó | `./mvnw verify` completo (373 tests y umbrales de JaCoCo), `node --test`, el CI en `develop`, un clon limpio con `docker compose up` (G1 en 2 min 45 s) y una compra real en Railway y en local. Cada test nuevo de seguridad se corrió también con la configuración vieja, para ver que fallaba |
| Un caso en que la IA se equivocó | (1) En `testing.md` puso como evidencia de casos nuevos una corrida del CI en la que esos tests todavía no existían: un "PASÓ" sin respaldo. Se detectó al revisar el diff y se cambió por la corrida local real. (2) Inventó el apellido de un integrante ("Federico Torres") y citó clases de test con nombres que no existían. Se corrigió al compararlo con el repositorio. (3) Un script de renumeración de defectos cambió dos veces los mismos Ids; se vio en la salida y se corrigió a mano |

### Juan Segundo Addamo: Claude Code

**Evidencia en Git:** 50 commits y 14 PR: seguridad por rol (PAS-6), link compartible y página
pública de la productora (PAS-25, PAS-26), JWT en el backend y en la web (PAS-33, PAS-34),
resiliencia y contrato de la API (PAS-52), seguridad del eje D (PAS-53), aviso de cancelación
(PAS-54), ZAP y SCA (PAS-61), Mercado Pago sandbox (PAS-62) y los defectos DEF-020 y DEF-021.

| Ítem | Juan Segundo Addamo |
|---|---|
| Versión de la herramienta | Claude Code (CLI de Anthropic) con los modelos Claude de cada momento del cuatrimestre, sobre el repositorio y con acceso a Git y GitHub |
| Para qué la usó | Implementar issues de seguridad y de la API: el paso de HTTP Basic a JWT (backend y web), la autorización por rol con `@PreAuthorize`, el timeout de 5 s con fallback, la Idempotency-Key, el ETag con 412 y los Problem Details, las pruebas del eje D (BOLA, BFLA, 429, inyección, headers), los escaneos de ZAP y dependencias, y la integración con el sandbox de Mercado Pago. También para redactar la documentación de cada issue (`CLAUDE.md`, `docs/http/`, informe de seguridad) |
| Un prompt representativo | Paráfrasis: "Tomá el issue PAS-53 de Linear, leé la consigna del eje D y el código de `seguridad`, proponé un plan y, cuando lo apruebe, implementá cada control con un test que falle antes del cambio" |
| Qué aceptó y qué descartó | Aceptó los cambios que venían con su test y el CI en verde. Mantuvo el criterio de **404 y no 403** para recursos ajenos y la lectura del rol vigente en cada request, aunque leerlo del token era más simple. Descartó dar permisos amplios (`chmod 777`) para que ZAP escribiera su reporte en el CI: el escaneo pasó a correr dentro de su contenedor |
| Cómo lo verificó | Con la suite del backend (`AutenticacionJwtTest`, `PruebasDeSeguridadTest`, `ProblemDetailsTest`), los archivos `.http` contra la app levantada, el reporte de ZAP (0 alertas High) y el Quality Gate de SonarCloud. Mercado Pago se probó con compras reales en el sandbox: `APRO` aprobado y `OTHE` rechazado |
| Un caso en que la IA se equivocó | (1) En el test de autorización, la IA esperaba **403** para un anónimo que pide un rol privilegiado; Spring responde **401** cuando no hay identidad. Se corrigió la matriz esperada del test (commit `d6c8c3a`) y quedó documentado: anónimo denegado = 401, autenticado sin permiso = 403. (2) Para que ZAP pudiera escribir su reporte, la IA agregó un `chmod 777` en el CI; SonarCloud lo marcó como problema de seguridad (S2612) y el Quality Gate quedó en rojo. Se corrigió en el PR #52 |

### Federico Torcini: Codex

**Evidencia en Git:** 27 commits y 17 PR, la mayoría desde ramas `codex/…`: ADR (PAS-10), informe de
la Obligatoria 1 (PAS-11), alta y padrón de productoras en la web (PAS-16), tickets con QR firmado
(PAS-20), validación en puerta (PAS-31), mensajería con Artemis (PAS-32), invitaciones y compra como
invitado, entrega del 16/11 (PAS-39, PAS-40), integración de SOAP, mensajería y Playwright, despliegue
en Railway (PAS-60), y el 30/11 el comprobante PDF por mail, Brevo, el mail de verificación y la traza
de Mercado Pago.

| Ítem | Federico Torcini |
|---|---|
| Versión de la herramienta | Codex (OpenAI), en su versión de agente sobre el repositorio, que trabaja en una rama `codex/…` y abre el PR |
| Para qué la usó | Implementar componentes y funcionalidades completas (tickets con QR, validación atómica, la cola JMS con facturación idempotente, invitaciones y compra como invitado), preparar el despliegue en Railway y redactar la documentación de entregas (ADR, informe de la O1, guion e informe del 16/11). El 30/11, para el comprobante PDF, el correo con Brevo y la verificación de email |
| Un prompt representativo | Paráfrasis: "Implementá PAS-32: la compra confirmada publica la orden en una cola de Artemis y Facturación la consume sin facturar dos veces la misma orden. Respetá las fronteras de los módulos y agregá los tests de integración" |
| Qué aceptó y qué descartó | Aceptó las implementaciones después de revisar el diff y ver el CI en verde. Descartó una guía para la defensa que había generado la IA (se revirtió el mismo día): la defensa tiene que ser de cada integrante. Dejó Brevo **apagado por defecto** y limitado a un destinatario de prueba, para no mandar mails reales desde la demo |
| Cómo lo verificó | Con los tests de integración contra Postgres y Artemis, el CI de cada PR, los E2E de Playwright y el despliegue real en Railway: una compra con su factura AUTORIZADA y los mails enviados |
| Un caso en que la IA se equivocó | (1) Para Artemis, la IA usó una imagen de Docker que no era la oficial vigente y el broker no levantaba como se esperaba; se cambió por la imagen oficial (commit `3938763`). (2) Generó una "guía de justificación para la defensa" que no correspondía entregar; se revirtió |

---

## 8.2 Plan de IA del equipo

Reglas que seguimos hasta la entrega final (30/11):

1. **La IA propone, la persona decide.** Nadie mergea un cambio que no entiende. La nota del TP es
   individual y cada integrante tiene que poder explicar cualquier parte, incluidos los tests.
2. **Primero el plan.** Para una tarea no trivial, la IA lee el issue y el código y propone un plan;
   el integrante lo aprueba o lo corrige antes de que cambie nada.
3. **Se verifica corriendo, no leyendo.** Todo cambio pasa por el CI. Un "CUMPLE" o un "PASÓ" sin
   una corrida que lo respalde no cuenta, y así se registra en el documento de testing.
4. **Sin secretos en los prompts ni en el repositorio.** Las claves viven en `.env` (ignorado por
   Git) y gitleaks revisa todo el historial en cada push. El caso del JWT en el resumen de k6 mostró
   que esta red funciona y que hay que revisar los archivos generados antes de commitearlos.
5. **Autoría declarada.** Los commits hechos con ayuda de IA llevan `Co-Authored-By` y los PR, la
   nota de la herramienta. Este documento se actualiza en cada entrega.
6. **Los errores de la IA se registran** como cualquier defecto, en [`defectos.md`](../defectos.md),
   y alimentan las lecciones aprendidas del documento de testing.
7. **En la recta final:** se usa para revisar consistencia entre la documentación y el código,
   preparar el ensayo de G1 a G9 y redactar; las decisiones de arquitectura y la defensa oral son de
   cada integrante.
