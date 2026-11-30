# Plan de entregas — lo que falta para aprobar Passly

> **Fuente única de "qué falta".** Armado el 14/11/2026 a partir del mensaje del profe
> ("TPO: entregas que quedan y horarios de exposición"). **Secciones 2 y 3 contrastadas contra
> el código el 30/11**, después de PAS-48 a PAS-66 y del chequeo global contra
> `Criterios_Testing_TPO_Clase15.pdf`. Cada issue que se cierra tacha su fila acá **y** actualiza CLAUDE.md §9.
> Si una consigna nueva contradice CLAUDE.md, manda este archivo.

**Estado:** ✅ hecho en `main` · 🟡 parcial · ❌ falta · ❓ sin verificar

## Fechas

| Entrega | Fecha | Carácter |
|---|---|---|
| 2.ª Entrega Parcial | **16/11** | El núcleo funcionando, en vivo |
| **Entrega final (única)** | **30/11** | Integración completa y prueba del sistema. G1 a G9 **eliminatorias**, tag `v1.0-final` |
| Recuperatorio | a confirmar | Mostrar qué se corrigió y dónde |

Horarios: el 16/11 va de G1 (13:30) a G13 (16:30), cada 15 minutos. El 30/11 el
orden se invierte. **No existe una entrega el 07/12:** la del 30/11 es la única y la última. Se pueden intercambiar turnos entre grupos avisando por Teams antes. **Llegar
antes**: si el equipo no está en su horario, queda *Ausente*.

Reglas generales: cada entrega se construye sobre la anterior, **todo se muestra funcionando en
vivo** y el alcance que se evalúa son **las historias de usuario comprometidas en la entrega del
diseño**.

---

## 1. 2.ª Entrega Parcial — 16/11

| Requisito de la consigna | Estado | Issue | Responsable |
|---|---|---|---|
| Componentes en capas desplegados | ✅ | — | — |
| Primer flujo de punta a punta | ✅ compra → QR → validación | — | — |
| Seguridad base: **autenticación con JWT** (backend) | ✅ `POST /api/auth/login` + Bearer (integrado en `main`) | [PAS-33](https://linear.app/passly/issue/PAS-33) | Juan |
| Seguridad base: **JWT en la app web** | ✅ guarda solo el token; 401 → login (integrado en `main`) | [PAS-34](https://linear.app/passly/issue/PAS-34) | Juan |
| Control de acceso por rol | ✅ `@PreAuthorize` + membresía por productora | — | — |
| **Patrón State** en la entidad central, **409** ante transición inválida | ✅ `EstadoDeEvento` + una clase por estado; cancelar con 409 al repetir | [PAS-35](https://linear.app/passly/issue/PAS-35) | Lucio |
| Patrones implementados **cada uno con su ADR** | ✅ ADR-003 a ADR-007 (Facade, Adapter/Port, DAO, State, stateful), [índice](adr/README.md) | [PAS-36](https://linear.app/passly/issue/PAS-36) | Lucio |
| Mensajería funcionando en al menos un proceso | ✅ cola `orden.pagada` (PAS-32) | — | — |
| Primeros tests unitarios | ✅ 4 clases nuevas de unitarios puros de negocio (Ventas, Productoras, Accesos, Invitaciones; 47 casos), 11 unitarias en total; CI con la suite completa | [PAS-38](https://linear.app/passly/issue/PAS-38) | Simón |
| Sin defectos conocidos sin registrar | ✅ ~~se pueden comprar entradas de un **borrador**~~ corregido y registrado como DEF-001 | [PAS-37](https://linear.app/passly/issue/PAS-37) | Simón |
| **Jira** al día | ✅ La cátedra acepta Linear como tablero. Casos y defectos vinculados a cada HU desde PAS-66 | [PAS-39](https://linear.app/passly/issue/PAS-39), [PAS-66](https://linear.app/passly/issue/PAS-66) | Fede, Lucio |
| Feedback del diseño incorporado | ❓ Registro preparado. Pendiente relevar devoluciones de O1, C2 y Teams | [PAS-39](https://linear.app/passly/issue/PAS-39) | Fede |
| Demo en vivo + documentación + declaración de IA | 🟡 guion e informe listos para revisión. Ensayo y presentación pendientes | [PAS-40](https://linear.app/passly/issue/PAS-40) | Fede |

**Tablero:** [PAS-33 a PAS-40 con responsables y estados](trazabilidad.md#tablero-del-1611).
La cátedra acepta Linear como tablero, así que no hay migración a Jira. Desde PAS-66 cada historia
tiene sus casos de prueba y sus defectos en Linear: ver
[trazabilidad.md](trazabilidad.md#casos-de-prueba-y-defectos-en-linear-pas-66). **QA designado: Simón Forteza** (PAS-67).

**Diseño:** [matriz de historias](trazabilidad.md) y [registro de feedback](feedback-diseno.md).
La HU-13 tiene seguimiento en [PAS-41](https://linear.app/passly/issue/PAS-41).

**Ensayo y presentación:** [guion](entrega-2/guion-demo.md) e [informe PDF](entrega-2/informe-segunda-entrega.pdf).
Ensayo grupal previsto para el 15/11 a la noche sobre `main` y una base descartable. PAS-35 ya integró
la cancelación y el ADR de State. Tras el ensayo, agregar fecha, asistentes, commit y defectos.
Después de exponer el 16/11, registrar el resultado y las observaciones para el 30/11.

---

## 2. Entrega final — 30/11: integración completa

| Requisito | Estado | Dónde |
|---|---|---|
| **SOAP** con AFIP, WSDL, **Fault** y **XXE** | ✅ Spring WS + JAXB contra un mock con TLS; Fault de negocio → factura RECHAZADA, técnico → reintento y DLQ; DTD y entidades externas rechazadas | PAS-50, ADR-010, `MensajeriaIntegrationTest` |
| REST con el sistema moderno | ✅ pasarela mock y Mercado Pago sandbox como segundo Adapter | PAS-29, PAS-62 |
| Mensajería: cola P2P y **tópico** | ✅ `orden.pagada` → Facturación; `ticket.emitido` → Accesos y Notificaciones | PAS-32, PAS-51 |
| **Broker apagado sin pérdida** | ✅ outbox transaccional | PAS-51, ADR-011 |
| **Timeout de 5 s con fallback** | ✅ pasarela y AFIP con TimeLimiter + circuit breaker (Resilience4j) | PAS-52, ADR-012 |
| Consumidores idempotentes y **DLQ** | ✅ en la cola y en las dos suscripciones del tópico | PAS-32, PAS-51 |
| **Idempotency-Key** y **ETag → 412** | ✅ compra con cuenta y como invitado; `If-Match` en la edición del evento | PAS-52 |
| Errores en **Problem Details** | ✅ todos, verificado por Schemathesis contra el contrato | PAS-52, DEF-015 |
| **Funcionalidad de IA** con gateway | ✅ asistente de descripción vía `ia-gateway` (Node). Sin API key responde el fallback | PAS-57, ADR-013, [ia.md](ia.md) |
| **QA designado** | ✅ Simón Forteza | PAS-67 |
| **CI** con cobertura, mutación y análisis estático | ✅ JaCoCo 80/70 y PIT 60 rompen el build; SonarCloud, gitleaks, Trivy, Newman, Schemathesis, Playwright y ZAP | PAS-49, PAS-59, PAS-61, PAS-63 |
| Plan de pruebas, trazabilidad, casos y defectos | ✅ [testing.md](entrega-final/testing.md): 16 HU, 98 criterios con su caso (74 % negativos o de borde), DEF-001 a DEF-022 en Linear | PAS-55, PAS-66, PAS-67 |
| Manual de usuario | ✅ [PDF en LaTeX](entrega-final/Passly_Manual_de_Usuario_Grupo2.pdf) con capturas del 30/11 (por rol, app móvil incluida) y [versión Markdown](manual-de-usuario.md). Documento técnico: [informe final en LaTeX](entrega-final/Passly_Informe_Final_Grupo2.pdf) | PAS-65, PAS-67 |
| **Ensayo de G1 a G9** | 🟡 chequeo hecho el 30/11 (tabla de abajo); falta el ensayo con todo el equipo | PAS-68 |

---

## 3. Entrega final — 30/11 (G1 a G9)

### Condiciones G1 a G9 (eliminatorias: con una sola que falle, se desaprueba)

Numeración de `Criterios_Testing_TPO_Clase15.pdf`, sección 2.

| | Condición | Estado al 30/11 |
|---|---|---|
| G1 | Build reproducible desde cero con **un solo comando**, en ≤ 15 min | ✅ clon limpio + `docker compose up`: 7 contenedores sanos en 2 min 45 s; compra, factura AUTORIZADA y mail en Mailpit |
| G2 | **Tag** de release en `main` antes del turno | ✅ `v1.0-final` en `main` (el mensaje de la cátedra), y `v1.0-testing` (el PDF de criterios) sobre el mismo commit, con el CI en verde |
| G3 | CI que compila, corre todas las pruebas y el análisis estático, **en verde sobre el tag** | ✅ 9 jobs verdes en `develop`; Quality Gate de SonarCloud aprobado (0 bugs, 0 vulnerabilidades, 0 hotspots) |
| G4 | Plan, trazabilidad, informe de ejecución y defectos **en Teams** | 🟡 [testing.md](entrega-final/testing.md) completo salvo número de grupo y captura del Quality Gate; falta exportar el PDF y subirlo |
| G5 | Tablero con cada caso y cada defecto con estado, responsable y HU | ✅ Linear (aceptado por la cátedra): etiquetas `HU-XX`, `Caso de prueba`, `Bug` y severidad (PAS-66) |
| G6 | Sin secretos en ningún commit | ✅ gitleaks sobre todo el historial en cada corrida del CI |
| G7 | Demo en vivo de punta a punta | ✅ en local (Compose) y en Railway, con factura y mail (verificado el 30/11) |
| G8 | Declaración de uso de IA completa | 🟡 [declaracion-ia.md](entrega-final/declaracion-ia.md): faltan las partes de Simón, Juan y Federico |
| G9 | Informe honesto: ningún defecto conocido omitido | ✅ DEF-001 a DEF-022 en `defectos.md`, `testing.md` y Linear; abierto solo DEF-014 (Menor) |

### Ejes A a E (mínimo 4 en **cada** eje)

| Eje | Peso | Estado al 30/11 |
|---|---|---|
| A — HU, criterios y documentación | 25 % | ✅ 16 HU en Gherkin con MoSCoW, 9 escenarios E2E en el CI, Lighthouse 100 y axe sin violaciones a 360/768/1280 px, manual. Falta: la app móvil en un equipo físico (tamaños y orientación) |
| B — Código y pruebas | 25 % | ✅ 373 tests; cobertura de negocio 97,0 % líneas y 86,5 % ramas; PIT 64 %; Newman sobre los 51 endpoints; **contrato** con Schemathesis (OpenAPI) y contra el WSDL; State con 409 |
| C — Integración y resiliencia | 20 % | ✅ SOAP con Fault y XXE, timeout de 5 s con fallback (pasarela y AFIP), broker apagado sin pérdida, DLQ, Idempotency-Key, ETag 412, k6 p95 14 ms |
| D — Seguridad | 20 % | ✅ BOLA, BFLA, JWT inválidos, inyección, XXE, 429 (no se saltea con `X-Forwarded-For`), ZAP sin alertas High, headers y cookies |
| E — IA | 10 % | 🟡 declaración y plan; funcionalidad con defensas OWASP LLM y fallback probados. EV-01 a EV-05 contra el modelo real necesitan API key (`npm run evaluar` en `ia-gateway`) |

### Otros pendientes

- Reintegros al cancelar un evento (HU-14): fuera de alcance, declarado. El aviso por mail ya está (PAS-54).
- Compensación del cobro best-effort (CLAUDE.md §10).

---

## 4. Para aprobar

- Asistencia y exposición en el horario del grupo.
- Documentación y presentación: sin ellas no se aprueba.
- La nota es **individual**: cada uno tiene que poder explicar cualquier parte del sistema, del
  código o de **los tests que escribió**.
- Un defecto crítico que encuentre el profe descuenta más que uno que hayamos reportado
  nosotros: **registrar los defectos apenas se encuentran**.
- IA generativa: declararla. Un "CUMPLE" dictaminado por IA sin evidencia cuenta como NO
  VERIFICABLE.
