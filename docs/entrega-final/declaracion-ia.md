# Passly: declaración de uso de inteligencia artificial

**Desarrollo de Aplicaciones II, UADE, 2.º cuatrimestre 2026.** Corte: 29/11/2026.
Condición G8 de la entrega final: secciones 8.1 (uso de IA en el desarrollo) y 8.2 (plan de IA).
La funcionalidad de IA **del producto** (el asistente de descripciones) se documenta aparte, en
[`docs/ia.md`](../ia.md) y en el [ADR-013](../adr/ADR-013-ia-con-gateway-propio.md).

> **Estado:** la parte de Lucio Dillon está completa. Las de Simón, Juan y Federico tienen la
> evidencia que surge de Git y quedan **a completar por cada integrante** antes de exportar el PDF
> final: el prompt representativo, lo descartado y el error de la IA no se pueden reconstruir desde
> afuera, y no se inventan.

## Resumen

| Integrante | Herramienta | Evidencia en el repositorio |
|---|---|---|
| Lucio Dillon | Claude Code 2.1.332 (CLI), con Claude Sonnet 5.5, Claude Opus 5.5 y antes Claude Sonnet 5 | 28 commits con `Co-Authored-By: Claude …`; 6 PR con la nota "Generated with Claude Code" |
| Simón Forteza | Claude Code, con Claude Sonnet 5 y Claude Opus 5.5 | 41 commits coautorados; 12 PR con la nota de Claude Code |
| Juan Segundo Addamo | Claude Code | 10 PR con la nota de Claude Code (PAS-33, 34, 52, 53, 54, 61, 62 y el plan de entregas) |
| Federico Torcini | Codex (OpenAI) | 10 PR desde ramas `codex/…` (PAS-10, 11, 20, 31, 32, 39, 40 y 60); el informe de la 2.ª entrega declara Codex |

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

### Simón Forteza: Claude Code (a completar)

**Evidencia en Git:** 41 commits coautorados (18 con Claude Sonnet 5 y 23 con Claude Opus 5.5) y 12
PR con la nota de Claude Code: PAS-8 (ventas, en dos PR), PAS-27 (diagrama SOA), PAS-28
(documentación funcional), PAS-37 (DEF-001), PAS-38 (tests unitarios), PAS-44/45, PAS-46, PAS-47
(portada), PAS-48 (build en un comando), los patrones de la clase 12 y la app móvil.

| Ítem | A completar por Simón |
|---|---|
| Versión de la herramienta | |
| Para qué la usó | |
| Un prompt representativo | |
| Qué aceptó y qué descartó | |
| Cómo lo verificó | |
| Un caso en que la IA se equivocó | |

### Juan Segundo Addamo: Claude Code (a completar)

**Evidencia en Git:** 10 PR con la nota de Claude Code: PAS-33 (JWT en el backend, en dos PR),
PAS-34 (JWT en la web), PAS-52 (resiliencia y API), PAS-53 (seguridad, eje D), PAS-54 (aviso de
cancelación), PAS-61 (ZAP y SCA, en dos PR), PAS-62 (Mercado Pago) y el plan de entregas.

| Ítem | A completar por Juan |
|---|---|
| Versión de la herramienta | |
| Para qué la usó | |
| Un prompt representativo | |
| Qué aceptó y qué descartó | |
| Cómo lo verificó | |
| Un caso en que la IA se equivocó | |

### Federico Torcini: Codex (a completar)

**Evidencia en Git:** 10 PR desde ramas `codex/…`: ADR (PAS-10), documentación de la O1 (PAS-11),
tickets y QR (PAS-20), validación (PAS-31), mensajería con Artemis (PAS-32), entrega del 16/11
(PAS-39 y PAS-40), integración de facturación, mensajería y E2E, y despliegue en Railway (PAS-60).
El [informe de la 2.ª entrega](../entrega-2/informe-segunda-entrega.md) declara Codex para contrastar
historias e issues, redactar el guion y el informe, generar el PDF y asistir con la verificación.

| Ítem | A completar por Federico |
|---|---|
| Versión de la herramienta | |
| Para qué la usó | |
| Un prompt representativo | |
| Qué aceptó y qué descartó | |
| Cómo lo verificó | |
| Un caso en que la IA se equivocó | |

---

## 8.2 Plan de IA del equipo

Reglas que seguimos y que valen hasta el 07/12:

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
7. **Hasta el 07/12:** se usa para revisar consistencia entre la documentación y el código,
   preparar el ensayo de G1 a G9 y redactar; las decisiones de arquitectura y la defensa oral son de
   cada integrante.
