# Trazabilidad de historias de usuario

Corte del 29/11/2026 sobre `develop`. **Esta tabla vincula cada historia con sus issues; la sección siguiente, con sus casos de prueba y defectos en Linear.** Los casos por endpoint de la colección de API (PAS-63) están en [pruebas-de-api.md](pruebas-de-api.md). La matriz criterio → caso → test → resultado → evidencia → defecto está en [entrega-final/testing.md](entrega-final/testing.md), parte 2. La [Obligatoria 1](entrega-o1/informe-obligatoria-1.md) describe el recorrido de publicación, venta y validación. El [documento funcional](funcional.md) define las historias HU-01 a HU-16 y sus criterios. La matriz toma esos identificadores como referencia y HU-15 y HU-16 se agregaron después de ese inventario. Queda pendiente cotejar el alcance con el material de diseño remitido a la cátedra si existe una versión distinta.

| Historia | Issues de alcance o implementación | Estado al corte | Evidencia para pruebas |
|---|---|---|---|
| HU-01 · Cartelera y página de productora | [PAS-12](https://linear.app/passly/issue/PAS-12), [PAS-17](https://linear.app/passly/issue/PAS-17), [PAS-26](https://linear.app/passly/issue/PAS-26), [PAS-47](https://linear.app/passly/issue/PAS-47) | Implementada | `docs/http/02-cartelera.http` |
| HU-02 · Llegar por el link de un evento | [PAS-25](https://linear.app/passly/issue/PAS-25) | Implementada | `docs/http/11-link-compartible.http` |
| HU-03 · Pagar con tarjeta y recibir QR | [PAS-8](https://linear.app/passly/issue/PAS-8), [PAS-20](https://linear.app/passly/issue/PAS-20), [PAS-29](https://linear.app/passly/issue/PAS-29), [PAS-30](https://linear.app/passly/issue/PAS-30), [PAS-37](https://linear.app/passly/issue/PAS-37), [PAS-52](https://linear.app/passly/issue/PAS-52), [PAS-62](https://linear.app/passly/issue/PAS-62) | Implementada. El control de estados vendibles se cerró en PAS-37 (DEF-001). | `docs/http/08-ventas.http`, `14-compra-fuera-de-venta.http` |
| HU-04 · Comprar como invitado y recuperar la orden | [PAS-42](https://linear.app/passly/issue/PAS-42), [PAS-30](https://linear.app/passly/issue/PAS-30) | Implementada. El flujo de recuperación se integró en [PR #27](https://github.com/SimonForteza/Passly/pull/27). | `docs/http/12-ventas-invitados.http` |
| HU-05 · Registrarse o iniciar sesión y volver al evento | [PAS-5](https://linear.app/passly/issue/PAS-5), [PAS-15](https://linear.app/passly/issue/PAS-15), [PAS-25](https://linear.app/passly/issue/PAS-25), [PAS-34](https://linear.app/passly/issue/PAS-34), [PAS-55](https://linear.app/passly/issue/PAS-55) | Implementada. DEF-006 corregido. | Casos CP-05-01 a CP-05-06 |
| HU-06 · Ver mis entradas y descargar los QR | [PAS-18](https://linear.app/passly/issue/PAS-18), [PAS-20](https://linear.app/passly/issue/PAS-20) | Implementada | Manual, sección Mis entradas |
| HU-07 · Crear productora | [PAS-13](https://linear.app/passly/issue/PAS-13), [PAS-16](https://linear.app/passly/issue/PAS-16) | Implementada. El alta directa desde la web se integró en [PR #27](https://github.com/SimonForteza/Passly/pull/27). | `docs/http/05-productoras.http` |
| HU-08 · Crear, editar y publicar evento | [PAS-12](https://linear.app/passly/issue/PAS-12), [PAS-17](https://linear.app/passly/issue/PAS-17), [PAS-19](https://linear.app/passly/issue/PAS-19), [PAS-35](https://linear.app/passly/issue/PAS-35), [PAS-47](https://linear.app/passly/issue/PAS-47) | Implementada. PAS-35 cambia cómo se aplican las reglas de transición. | `docs/http/10-edicion-eventos.http` |
| HU-09 · Compartir el link del evento | [PAS-25](https://linear.app/passly/issue/PAS-25) | Implementada | Manual, gestión del evento |
| HU-10 · Invitar a staff y validadores | [PAS-43](https://linear.app/passly/issue/PAS-43), [PAS-13](https://linear.app/passly/issue/PAS-13), [PAS-16](https://linear.app/passly/issue/PAS-16) | Implementada. El flujo de invitación por correo se integró en [PR #27](https://github.com/SimonForteza/Passly/pull/27). | `docs/invitaciones-y-compra-invitada.md` |
| HU-11 · Validar el QR con uso único | [PAS-20](https://linear.app/passly/issue/PAS-20), [PAS-31](https://linear.app/passly/issue/PAS-31) | Implementada en la web y en la app Android (`app-validador/`). | `docs/http/09-accesos.http` y `/validar` |
| HU-12 · Dar de alta usuarios con roles especiales | [PAS-5](https://linear.app/passly/issue/PAS-5), [PAS-6](https://linear.app/passly/issue/PAS-6), [PAS-15](https://linear.app/passly/issue/PAS-15), [PAS-33](https://linear.app/passly/issue/PAS-33) | Implementada | `docs/http/07-seguridad.http` |
| HU-13 · Recibir entradas por correo con cuenta | [PAS-41](https://linear.app/passly/issue/PAS-41), [PAS-51](https://linear.app/passly/issue/PAS-51) | Implementada | `MensajeriaOutboxIntegrationTest`, `docs/mensajeria.md` |
| HU-14 · Cancelar un evento y avisar a los compradores | [PAS-35](https://linear.app/passly/issue/PAS-35), [PAS-37](https://linear.app/passly/issue/PAS-37), [PAS-54](https://linear.app/passly/issue/PAS-54) | Implementada. PAS-35 cubre la cancelación, PAS-37 protege la venta y PAS-54 encola el aviso por mail a cada comprador. Los reintegros quedan fuera de alcance. | `CancelacionDeEventoTest`, `AvisoDeCancelacionIntegrationTest`, `EventoServiceImplTest` |
| HU-15 · Facturar cada orden pagada | [PAS-32](https://linear.app/passly/issue/PAS-32), [PAS-50](https://linear.app/passly/issue/PAS-50), [PAS-51](https://linear.app/passly/issue/PAS-51) | Implementada contra el mock SOAP de AFIP | `MensajeriaIntegrationTest`, `MensajeriaOutboxIntegrationTest` |
| HU-16 · Sugerir la descripción de un evento con IA | [PAS-57](https://linear.app/passly/issue/PAS-57) | Implementada. La evaluación con modelo real (EV-01 a EV-05) se corre con API key. | `AsistenteIntegrationTest`, `gateway.test.mjs`, `docs/ia.md` |

## Casos de prueba y defectos en Linear (PAS-66)

Los casos de prueba son documentación: su fuente es [entrega-final/testing.md](entrega-final/testing.md) (partes 2
y 3), con el resultado de cada corrida. En Linear **no hay un issue por caso**. Cada historia tiene un ticket de
implementación con la etiqueta `Caso de prueba` y un comentario con la tabla de sus casos: id, criterio, tipo,
prioridad, resultado real y test. Los resultados son de la corrida del CI
[#46312242690](https://github.com/SimonForteza/Passly/actions/runs/46312242690) y de la ejecución manual del 29/11.
Los defectos sí son trabajo: cada uno es un issue con la etiqueta `Bug` (ver [defectos.md](defectos.md)).

**Etiquetas:**

- `HU-01` … `HU-16`, del grupo `HU`: en todos los tickets de implementación de la historia y en sus defectos.
- `Caso de prueba`: en el ticket que lleva el comentario con los casos.
- `Crítica`, `Mayor` y `Menor`, del grupo `Severidad`: en cada defecto, junto con `Bug`.

| Historia | Ticket con los casos | Resultado | Otros tickets con la etiqueta | Defectos |
|---|---|---|---|---|
| HU-01 | [PAS-26](https://linear.app/passly/issue/PAS-26) | 4 de 4 | PAS-12, PAS-17, PAS-47 | — |
| HU-02 | [PAS-25](https://linear.app/passly/issue/PAS-25) | 4 de 4 | — | — |
| HU-03 | [PAS-8](https://linear.app/passly/issue/PAS-8) | 10 de 10 | PAS-20, PAS-29, PAS-30, PAS-52, PAS-62 | DEF-001 (PAS-37), DEF-013 (PAS-80), DEF-021 (PAS-87), DEF-022 (PAS-89) |
| HU-04 | [PAS-42](https://linear.app/passly/issue/PAS-42) | 7 de 7 | PAS-30 | — |
| HU-05 | [PAS-15](https://linear.app/passly/issue/PAS-15) | 6 de 6 | PAS-5, PAS-25, PAS-34 | DEF-003 (PAS-70), DEF-006 (PAS-73) |
| HU-06 | [PAS-18](https://linear.app/passly/issue/PAS-18) | 5 de 5 | PAS-20 | DEF-020 (PAS-86) |
| HU-07 | [PAS-13](https://linear.app/passly/issue/PAS-13) | 5 de 5 | PAS-16 | DEF-010 (PAS-77), DEF-011 (PAS-78), DEF-016 (PAS-83) |
| HU-08 | [PAS-19](https://linear.app/passly/issue/PAS-19) | 9 de 9 | PAS-12, PAS-17, PAS-35, PAS-47 | DEF-004 (PAS-71), DEF-011 (PAS-78) |
| HU-09 | [PAS-25](https://linear.app/passly/issue/PAS-25) | 3 de 3 | — | — |
| HU-10 | [PAS-43](https://linear.app/passly/issue/PAS-43) | 6 de 6 | PAS-13, PAS-16 | — |
| HU-11 | [PAS-31](https://linear.app/passly/issue/PAS-31) | 8 de 8 (CP-11-08, manual con la app móvil, 30/11) | PAS-20 | — |
| HU-12 | [PAS-6](https://linear.app/passly/issue/PAS-6) | 4 de 4 | PAS-5, PAS-15, PAS-33 | DEF-003 (PAS-70) |
| HU-13 | [PAS-41](https://linear.app/passly/issue/PAS-41) | 5 de 5 | PAS-51 | DEF-012 (PAS-79) |
| HU-14 | [PAS-54](https://linear.app/passly/issue/PAS-54) | 6 de 6 | PAS-35, PAS-37 | DEF-001 (PAS-37), DEF-009 (PAS-76) |
| HU-15 | [PAS-50](https://linear.app/passly/issue/PAS-50) | 8 de 8 | PAS-32, PAS-51 | DEF-008 (PAS-75), DEF-018 (PAS-85), DEF-019 (PAS-88) |
| HU-16 | [PAS-57](https://linear.app/passly/issue/PAS-57) | 8 de 8 | — | — |

PAS-25 lleva dos comentarios, uno por HU-02 y otro por HU-09. Los defectos que no son de una historia (DEF-002,
DEF-005, DEF-007 y DEF-014) tienen `Bug` y severidad, sin etiqueta `HU`.

**Vista "Trazabilidad por HU"** (en Linear se crea a mano: la API no guarda vistas):

1. En el equipo Passly, abrir **All issues** y elegir **Filter → Labels** con las 16 etiquetas `HU-XX`.
2. En **Display**, agrupar por **Label group: HU** y mostrar las etiquetas en las filas.
3. Guardarla como vista del equipo, con el nombre **Trazabilidad por HU**.

Cada grupo muestra los tickets de la historia, el que tiene la etiqueta `Caso de prueba` (con el comentario de sus
casos) y sus defectos con su estado. Para ver una sola historia, alcanza con el filtro `Label = HU-05`.

## Tablero del 16/11

Responsables y estados en Linear al 14/11/2026, antes de enviar los cambios de PAS-39 y PAS-40 a revisión.

| Issue | Responsable | Estado |
|---|---|---|
| [PAS-33](https://linear.app/passly/issue/PAS-33) | Juan Segundo Addamo | Done |
| [PAS-34](https://linear.app/passly/issue/PAS-34) | Juan Segundo Addamo | Done |
| [PAS-35](https://linear.app/passly/issue/PAS-35) | Lucio Dillon | In Progress |
| [PAS-36](https://linear.app/passly/issue/PAS-36) | Lucio Dillon | Todo |
| [PAS-37](https://linear.app/passly/issue/PAS-37) | Simón Forteza | Todo |
| [PAS-38](https://linear.app/passly/issue/PAS-38) | Simón Forteza | In Progress |
| [PAS-39](https://linear.app/passly/issue/PAS-39) | FedeTor | Todo |
| [PAS-40](https://linear.app/passly/issue/PAS-40) | FedeTor | Todo |

El [equipo Passly en Linear](https://linear.app/passly) mantiene los estados actuales. El vínculo de cada criterio con su caso, su test y su resultado está en [entrega-final/testing.md](entrega-final/testing.md).
