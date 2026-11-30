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

> Borrador armado el 30/11 con hechos de la sesión y de Git. **Simón lo revisa y lo confirma** antes
> de exportar el PDF.

| Ítem | Simón Forteza |
|---|---|
| Versión de la herramienta | Claude Code 2.1.332 (CLI), con Claude Opus 5.5; antes, Claude Sonnet 5 |
| Para qué la usó | Implementar issues de punta a punta: build en un comando y Flyway (PAS-48), CI de calidad con PIT, umbrales y gitleaks (PAS-49), asistente de IA con gateway (PAS-57), Supabase (PAS-58) y el documento de testing (PAS-67). El 30/11, un chequeo global contra los criterios de la cátedra, que encontró las pruebas de contrato faltantes (Schemathesis y WSDL) y los defectos DEF-012, DEF-013 y DEF-015 a DEF-018. También para cargar issues y comentarios en Linear |
| Un prompt representativo | "Haz el chequeo COMPLETO y GLOBAL DEL PROYECTO. INCLUYENDO TODOS LOS ASPECTOS PARA QUE OBTENGAMOS EL 10." La IA armó un plan contra el PDF de criterios (G1 a G9 y ejes A a E), y Simón lo aprobó antes de que tocara el código |
| Qué aceptó y qué descartó | Aceptó cada arreglo con un test que fallaba antes y pasaba después (DEF-013, límite de login por IP, XXE, AFIP lento). Descartó sacar la cola serial del frontend, aunque ya no hacía falta tras DEF-013: no aportaba y agregaba riesgo justo antes de la entrega. El borrado de volúmenes de Docker lo frenó el modo automático y lo ejecutó Simón a mano |
| Cómo lo verificó | `./mvnw verify` completo (373 tests y umbrales de JaCoCo), `node --test`, el CI en `develop`, un clon limpio con `docker compose up` (G1 en 2 min 45 s) y una compra real en Railway y en local. Cada test nuevo de seguridad se corrió también con la configuración vieja, para ver que fallaba |
| Un caso en que la IA se equivocó | (1) En `testing.md` puso como evidencia de casos nuevos una corrida del CI en la que esos tests todavía no existían: un "PASÓ" sin respaldo. Se detectó al revisar el diff y se cambió por la corrida local real. (2) Inventó el apellido de un integrante ("Federico Torres") y citó clases de test con nombres que no existían. Se corrigió al compararlo con el repositorio. (3) Un script de renumeración de defectos cambió dos veces los mismos Ids; se vio en la salida y se corrigió a mano |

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
