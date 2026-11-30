# Passly: qué falta para el lunes 30/11

*Resumen para todo el equipo, armado el sábado 28/11. Objetivo: llegar al lunes con la entrega final completa (la del 07/12) y apuntar al 10.*

> **En una frase:** el producto ya funciona. Lo que falta es (1) dos integraciones obligatorias del TP, (2) la resiliencia y la seguridad que la cátedra prueba en vivo, (3) las herramientas de testing que exige el PDF y (4) la documentación de QA. Son **22 tareas en Linear**, todas con fecha 30/11.

---

## 1. Cómo nos evalúan

### Las 9 condiciones eliminatorias (G1 a G9)

**Si falla una sola, se desaprueba** sin importar lo demás.

| | Condición | Cómo lo verifica el profe | Estado | Tarea |
|---|---|---|---|---|
| G1 | Todo levanta con **un solo comando**, en ≤ 15 min | Clona el repo y sigue solo el README | 🔴 Hoy son 3 pasos | PAS-48 |
| G2 | Tag **`v1.0-final`** en `main` antes del turno | Fecha del tag | 🔴 Sin tags | PAS-68 |
| G3 | CI en verde con tests **y análisis estático** | Link al run | 🟡 Falta Sonar | PAS-49 |
| G4 | Plan de pruebas, trazabilidad, informe y defectos en Teams | Archivos en Teams | 🔴 | PAS-67 |
| G5 | Tablero con casos y defectos vinculados a cada HU | Acceso al tablero (**Linear aceptado ✅**) | 🟡 | PAS-66 |
| G6 | Sin secretos en el historial de Git | gitleaks en vivo | 🟡 Sin escanear | PAS-49 |
| G7 | Demo en vivo de punta a punta | En clase | 🟢 Ensayar | PAS-68 |
| G8 | Declaración de uso de IA | Documento | 🔴 | PAS-65 |
| G9 | Informe honesto: ningún defecto escondido | Compara informe, tablero y demo | 🟡 | PAS-66 |

### Los 5 ejes (mínimo 4 en **cada uno**)

| Eje | Peso | Qué piden (lo más importante) |
|---|---|---|
| **A** · HU y documentación | 25 % | HU en Gherkin con ≥ 3 criterios; ≥ 5 E2E en CI; Lighthouse ≥ 90; manual usable por alguien de afuera |
| **B** · Código y tests | 25 % | Cobertura ≥ 80 % líneas / 70 % ramas; mutation ≥ 60 %; Sonar aprobado; colección de API; 0 flaky |
| **C** · Integración | 20 % | SOAP con Fault; timeout de 5 s; broker apagado sin pérdida; DLQ; Idempotency-Key; ETag 412; k6 p95 < 500 ms |
| **D** · Seguridad | 20 % | BOLA, BFLA, JWT inválido, inyecciones, XXE, **429**, ZAP sin High, headers y cookies |
| **E** · IA | 10 % | Declaración de IA + **funcionalidad de IA probada** (prompt injection, fallback) |

---

## 2. Qué ya está y qué falta

| 🟢 Ya está (solo se muestra) | 🔴 Falta |
|---|---|
| 10 módulos con fronteras verificadas (Modulith) | Integración **SOAP con AFIP** (Fault + XXE) |
| Carrito stateful + servicios stateless | **Tópico `ticket.emitido`** (2.º proceso async, obligatorio) |
| Patrón State con 409 y 9 ADR | **Outbox**: no perder mensajes con el broker caído |
| JWT + roles + membresía por productora | **Timeout de 5 s con fallback** (Resilience4j) |
| Compra transaccional, QR firmado y validación | Idempotency-Key en la compra con cuenta y **ETag → 412** |
| Cola `orden.pagada` con DLQ e idempotencia | **429** en el login, headers de seguridad, ZAP |
| Pasarela de pago REST (mock) | **Funcionalidad de IA** con gateway |
| App web + app móvil del validador | Sonar, PIT, E2E, Newman, k6, Lighthouse |
| CI con JaCoCo (94,8 % / 80,8 %) | Docker para todo (G1), Flyway, Supabase, deploy |
| | HU-13 (mail de entradas) y HU-14 (aviso al cancelar) |
| | Documentación de QA y documento técnico final |

---

## 3. Tareas por persona

Links: `https://linear.app/passly/issue/<ID>`. Cada issue tiene su lista de "Cómo se demuestra".

### Simón (QA designado): 6 tareas

| Tarea | ID | Prioridad | Qué es, en simple |
|---|---|---|---|
| G1 · Un solo comando | PAS-48 | 🔥 Urgente | Dockerfiles, compose con todo, `.env` obligatorio, Flyway y README |
| CI de calidad | PAS-49 | 🔥 Urgente | Sonar, PIT ≥ 60 %, umbral de cobertura, Trivy, gitleaks, Testcontainers |
| IA · Asistente de descripción | PAS-57 | 🔥 Urgente | Botón "Sugerir descripción" + gateway con timeout y fallback, y sus tests |
| Supabase | PAS-58 | Alta | Proyecto, migraciones y conexión por el 5432 |
| PDF de testing (QA) | PAS-67 | 🔥 Urgente | Junta los 8 entregables en un PDF para Teams |
| Release | PAS-68 | 🔥 Urgente | Ensayo de G1 a G9, tag `v1.0-final` y ensayo de la demo |

### Fede: 5 tareas

| Tarea | ID | Prioridad | Qué es, en simple |
|---|---|---|---|
| SOAP AFIP | PAS-50 | 🔥 Urgente | Mock AFIP con WSDL + Adapter + Fault + XXE ("AFIP con cola") |
| Tópico + outbox | PAS-51 | 🔥 Urgente | `ticket.emitido` con 2 suscriptores; sin pérdida con el broker caído |
| HU-13 · Mail de entradas | PAS-41 | Alta | Mandar las entradas por mail a compradores con cuenta |
| 5 E2E con Playwright | PAS-59 | 🔥 Urgente | 5 recorridos automáticos en el CI |
| Deploy en Railway | PAS-60 | Media | Backend + broker en Railway y web publicada, con HTTPS |

### Juanse: 4 tareas

| Tarea | ID | Prioridad | Qué es, en simple |
|---|---|---|---|
| Resiliencia + API REST | PAS-52 | 🔥 Urgente | Timeout de 5 s con fallback, Idempotency-Key, ETag 412, Problem Details |
| Seguridad (eje D) | PAS-53 | 🔥 Urgente | 429 en el login, headers, cookies, tests de BOLA, BFLA e inyección |
| Escaneos + informe de seguridad | PAS-61 | Alta | ZAP sin High, CVE y la matriz SEC con evidencia |
| Mercado Pago sandbox | PAS-62 | Media | Segundo Adapter de pago ("conectar MP"), con el mock por defecto |

### Lucio: 7 tareas (las más livianas)

| Tarea | ID | Prioridad | Qué es, en simple |
|---|---|---|---|
| HU-14 · Aviso al cancelar | PAS-54 | Alta | Mail a los compradores cuando se cancela un evento |
| HU en Gherkin + trazabilidad | PAS-55 | 🔥 Urgente | Criterios Dado/Cuando/Entonces, matriz y casos (≥ 40 % negativos) |
| Colección Newman | PAS-63 | Alta | Pruebas de API de todos los endpoints, en CI |
| Mediciones | PAS-64 | Alta | k6 (p95 < 500 ms), Lighthouse ≥ 90, responsive y app móvil |
| Documentación final | PAS-65 | Alta | Documento técnico, ADR nuevos, manual y declaración de IA |
| Tablero al día | PAS-66 | Alta | Casos y defectos en Linear, docs actualizadas |
| Temas visuales | PAS-56 | Baja | Claro, oscuro y normal (punto extra, si sobra tiempo) |

---

## 4. Orden de trabajo

**Sábado 28: lo que destraba al resto**

- Simón: **PAS-48 (G1) primero**, porque bloquea los E2E, Newman, k6, ZAP, la IA y Supabase. Después PAS-49.
- Fede: PAS-50 (SOAP) y PAS-51 (tópico + outbox).
- Juanse: PAS-52 (resiliencia y API) y PAS-53 (seguridad).
- Lucio: PAS-55 (Gherkin y trazabilidad) y PAS-54 (HU-14).

**Domingo 29: lo que depende de lo anterior**

- Simón: PAS-57 (IA) y PAS-58 (Supabase).
- Fede: PAS-41 (mail de entradas), PAS-59 (E2E) y PAS-60 (deploy).
- Juanse: PAS-61 (ZAP e informe) y PAS-62 (Mercado Pago).
- Lucio: PAS-63 (Newman), PAS-64 (mediciones) y PAS-65 (documentación).

**Domingo a la noche y lunes temprano: cierre**

- Lucio: PAS-66 (tablero al día).
- Simón: PAS-67 (PDF de QA) y PAS-68 (tag y ensayo con todo el equipo).

> **Regla para el domingo a la noche:** lo Urgente primero. Mercado Pago, el deploy y los temas visuales son puntos extra: si no llegan, no se pierde la entrega.

---

## 5. Checklist antes de poner el tag

- [ ] Clon limpio → `cp .env.example .env` → `docker compose up` → todo arriba en ≤ 15 min.
- [ ] CI en verde: tests, cobertura ≥ 80/70, PIT ≥ 60 %, Sonar aprobado, Newman, Playwright, en ≤ 15 min.
- [ ] 3 corridas seguidas del CI con el mismo resultado.
- [ ] gitleaks limpio, ZAP sin High, ninguna CVE crítica sin mitigar.
- [ ] k6: p95 < 500 ms y < 1 % de errores. Lighthouse ≥ 90.
- [ ] Demos listas: broker apagado, mensaje duplicado, DLQ, AFIP lento y Fault, XXE, Idempotency-Key, ETag 412, 429, BOLA, BFLA, JWT inválido, IA con injection y con el proveedor caído.
- [ ] Mutación manual: invertir una condición → al menos un test falla.
- [ ] 0 defectos Bloqueantes o Críticos; como mucho 3 Mayores, con workaround.
- [ ] PDF de testing y documento técnico en Teams antes de las 13:30.
- [ ] Cada integrante puede explicar cualquier parte y los tests que escribió.
