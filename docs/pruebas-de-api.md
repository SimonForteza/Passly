# Pruebas de API: casos por endpoint (PAS-63)

> Generado por `tests/api/verificar-cobertura.mjs --escribir`. No editar a mano: el CI falla si
> no coincide con los controllers y la colección.

Colección: [`tests/api/passly.postman_collection.json`](../tests/api/passly.postman_collection.json).
Cómo correrla: [`tests/api/README.md`](../tests/api/README.md). El resultado de cada corrida está en el
artefacto `reporte-newman` del CI.

**53 endpoints**, cada uno con al menos un caso de éxito y uno de error.

| Endpoint | Éxito | Error |
|---|---|---|
| `GET /actuator/health` | **200** sistema arriba | **401** token adulterado en ruta pública |
| `GET /actuator/modulith` | **200** con sesión | **401** sin sesión |
| `POST /api/accesos/validaciones` | **200** ingreso válido | **403** un comprador no valida<br>**400** solicitud vacía |
| `POST /api/asistente/descripciones` | **200** sugerencia (proveedor simulado) | **400** sin nombre<br>**403** comprador |
| `POST /api/auth/login` | **200** login de comprador | **401** clave incorrecta<br>**400** sin datos<br>**429** sexto intento fallido |
| `GET /api/eventos` | **200** cartelera filtrada por productora | **400** filtro que no es un número |
| `POST /api/eventos` | **201** crea el borrador (Principal) | **400** fecha pasada y sin entradas<br>**403** productora ajena |
| `GET /api/eventos/{id}` | **200** el dueño ve su borrador, con ETag<br>**304** If-None-Match igual | **404** borrador pedido por un anónimo |
| `PUT /api/eventos/{id}` | **200** edita el borrador con If-Match | **412** If-Match viejo |
| `POST /api/eventos/{id}/cancelacion` | **200** cancela | **409** ya cancelado |
| `DELETE /api/eventos/{id}/portada` | **200** quita la portada | **403** productora ajena |
| `GET /api/eventos/{id}/portada` | **200** el dueño ve la portada del borrador | **404** portada de un borrador pedida por un anónimo |
| `PUT /api/eventos/{id}/portada` | **200** sube la portada | **400** archivo que no es imagen |
| `POST /api/eventos/{id}/publicacion` | **200** publica | **409** ya publicado |
| `POST /api/eventos/{id}/tipos-entrada` | **201** agrega una categoría | **409** nombre repetido |
| `PUT /api/eventos/{id}/tipos-entrada/{idTipo}` | **200** edita el tipo en borrador | **404** tipo que no es del evento |
| `POST /api/eventos/{id}/tipos-entrada/{idTipo}/ampliacion-de-cupo` | **200** amplía el cupo | **400** cantidad cero |
| `GET /api/facturas/ordenes/{idOrden}` | **200** factura autorizada por AFIP | **404** factura de otra persona |
| `GET /api/invitaciones` | **200** consulta con el token del correo | **404** token inventado |
| `POST /api/invitaciones/aceptacion` | **200** la persona invitada acepta | **403** otra cuenta con el enlace |
| `POST /api/pagos` | **201** cobro aprobado | **402** cobro rechazado<br>**403** comprador (BFLA) |
| `POST /api/pagos/{idPago}/reversion` | **200** revierte | **403** pago ajeno<br>**409** ya revertido |
| `GET /api/productoras` | **200** listado público | **401** token adulterado en ruta pública |
| `POST /api/productoras` | **201** alta; quien la crea queda como dueño | **409** nombre repetido<br>**400** logo con javascript: |
| `GET /api/productoras/{id}` | **200** detalle público | **404** no existe |
| `GET /api/productoras/{id}/invitaciones` | **200** listado | **403** quien no es dueño |
| `POST /api/productoras/{id}/invitaciones` | **200** invita staff | **409** ya hay una pendiente<br>**400** no se invita como dueño |
| `DELETE /api/productoras/{id}/invitaciones/{invitacion}` | **204** revoca | **403** quien no es dueño |
| `POST /api/productoras/{id}/invitaciones/{invitacion}/reenvio` | **200** reenvía | **404** no existe |
| `GET /api/productoras/{id}/miembros` | **200** padrón | **403** productora ajena |
| `POST /api/productoras/{id}/miembros` | **201** suma un validador | **409** ya es miembro<br>**403** productora ajena |
| `GET /api/productoras/{idProductora}/eventos` | **200** backoffice, con borradores | **403** productora ajena |
| `GET /api/productoras/mias` | **200** las propias | **401** sin sesión |
| `GET /api/tickets/ordenes/{idOrden}` | **200** un QR por entrada | **401** sin sesión |
| `GET /api/tipos-entrada/{id}/disponibilidad` | **200** disponibilidad | **404** tipo que no existe |
| `GET /api/usuarios` | **200** listado como admin | **403** comprador (BFLA) |
| `POST /api/usuarios` | **201** alta de comprador (duenio) | **409** email repetido<br>**400** datos inválidos<br>**401** anónimo pide rol ADMIN |
| `GET /api/usuarios/{id}` | **200** perfil propio | **403** perfil ajeno (BOLA)<br>**404** no existe |
| `GET /api/usuarios/me` | **200** quién soy | **401** token adulterado |
| `POST /api/usuarios/verificar-email` | **204** confirma el email con el enlace recibido | **400** rechaza un enlace ya usado |
| `DELETE /api/ventas/carrito` | **200** abandona el carrito | **401** sin sesión |
| `GET /api/ventas/carrito` | **200** ver el carrito | **401** sin sesión |
| `POST /api/ventas/carrito/items` | **200** agrega dos entradas | **409** entrada de un borrador |
| `GET /api/ventas/compradores/{idComprador}/ordenes` | **200** mi historial | **403** historial ajeno |
| `DELETE /api/ventas/invitados/carrito` | **204** vacía el carrito | **403** pedido desde otro sitio |
| `GET /api/ventas/invitados/carrito` | **200** ver el carrito invitado | **401** token adulterado |
| `POST /api/ventas/invitados/carrito/items` | **200** agrega sin sesión | **404** entrada de un borrador |
| `GET /api/ventas/invitados/orden` | **200** con el token privado | **404** token inventado |
| `POST /api/ventas/invitados/ordenes` | **200** compra sin cuenta | **400** clave que no es UUID<br>**402** tarjeta rechazada |
| `POST /api/ventas/invitados/recuperacion` | **202** pide un enlace nuevo | **400** email inválido |
| `POST /api/ventas/invitados/transferencia` | **200** pasa la selección a la cuenta | **401** sin sesión |
| `POST /api/ventas/ordenes` | **201** compra confirmada | **400** sin Idempotency-Key<br>**402** tarjeta rechazada<br>**503** pasarela caída<br>**409** la misma clave con otra tarjeta |
| `GET /api/ventas/ordenes/{id}` | **200** mi orden | **404** orden de otra persona |

## Fuera de la colección

- **Facturas:** no tienen endpoint. Se generan desde la cola `orden.pagada` y las prueban los tests
  de integración de mensajería.
- **`/mock/pasarela-pago/**`:** simula al proveedor de pagos externo; se ejercita a través de las
  compras y de `/api/pagos`.
