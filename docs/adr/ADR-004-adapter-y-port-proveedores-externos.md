# ADR-004: Port y Adapter para los proveedores externos

- Estado: Aceptado
- Fecha: 2026-11-15
- Responsables: Equipo Passly
- Alcance: Componentes `ventas`, `pagos` y `facturacion`

## Contexto

Passly depende de dos proveedores externos con protocolos distintos: una pasarela de pago REST y AFIP, un servicio legado SOAP con WSDL. Ninguno se controla desde Passly: pueden cambiar de proveedor, de version o caerse.

Cuando se implemento Ventas (PAS-8) el componente de Pagos todavia no existia. Ventas necesitaba cobrar igual, y el dia que Pagos existiera tenia que poder usarlo sin reescribir la compra. Con Facturacion pasa lo mismo: el registro de facturas por cola existe (PAS-32), pero el cliente SOAP de AFIP quedaba para el 30/11 (llegó con PAS-50: ver la actualización de Facturación y [ADR-010](ADR-010-soap-afip-y-proteccion-xxe.md)).

## Fuerzas y restricciones

- La logica de negocio no tiene que conocer el protocolo (REST, SOAP) ni los tipos del proveedor.
- Cambiar de proveedor tiene que ser escribir otro adapter, no tocar la orquestacion.
- Hay que distinguir el rechazo de negocio (la pasarela dijo que no, 402) de la caida tecnica (no respondio, 503).
- Las llamadas externas quedan fuera de toda transaccion (ADR-003).
- Los datos de tarjeta no se persisten.

## Alternativas consideradas

### Llamar a `PagoService` directo desde `VentaServiceImpl`

Es menos codigo. Descartada: `VentaServiceImpl` quedaria atado a los DTO y excepciones de `pagos`, y no se habria podido implementar Ventas antes que Pagos. Ademas, el contrato publico de Ventas (`VentaService.confirmarCompra`) terminaria exponiendo un tipo de otro modulo.

### Usar el cliente HTTP o SOAP directamente en el negocio

Por ejemplo, un `RestClient` dentro de `VentaServiceImpl`. Descartada: mezcla protocolo con reglas de negocio y no se puede probar sin red.

### Port y Adapter

Una interfaz definida por quien la necesita (el Port), en su propio vocabulario, y una clase que la implementa traduciendo al proveedor concreto (el Adapter).

## Decision

### Pago (implementado)

```
VentaServiceImpl -> PasarelaDePago (Port) -> PasarelaDePagoReal (Adapter) -> PagoService
    -> PagoServiceImpl (resiliencia + persistencia) -> ProveedorDePago (Port)
        -> ProveedorMock (Adapter, default)        -> mock REST del mismo proceso
        -> ProveedorMercadoPago (Adapter, PAS-62)  -> API de Mercado Pago (sandbox)
```

- `ventas.internal.negocio.PasarelaDePago` es el Port: `cobrar(importe, referencia, tarjeta)` y `revertir(idComprobante)`, con tipos propios de Ventas (`ventas.dto.DatosDeTarjetaDTO`, `ComprobanteDeCobroDTO`, `ventas.PagoRechazadoException`).
- `ventas.internal.negocio.PasarelaDePagoReal` es el Adapter: traduce el `DatosDeTarjetaDTO` de Ventas al de Pagos y la `pagos.PagoRechazadoException` a la de Ventas. Es la unica clase de Ventas que importa `com.passly.pagos`.
- `pagos.internal.negocio.PagoServiceImpl` le aplica la resiliencia de PAS-52 a cada llamada (timeout de 5 s, reintento acotado, circuit breaker y el fallback `PasarelaDePagoNoDisponibleException`, 503), persiste el intento y traduce el rechazo a `PagoRechazadoException` (402). No sabe con qué proveedor habla: usa el Port `pagos.internal.ProveedorDePago`.
- `pagos.internal.proveedores.ProveedorMock` es el adapter por defecto: le habla por HTTP real al mock `pagos.internal.pasarelamock.MockPasarelaDePagoController`, que corre en el mismo proceso. La URL sale de `passly.pagos.pasarela.base-url`.

### Segundo proveedor de pago: Mercado Pago (PAS-62)

`pagos.internal.proveedores.ProveedorMercadoPago` es otro adapter del mismo Port, contra la API de Mercado Pago en sandbox. Busca el medio de pago por el BIN, tokeniza la tarjeta y crea el pago con `binary_mode` (aprobado o rechazado en el acto). La reversión es una devolución total. La clave de idempotencia es la Idempotency-Key de la compra, así que un reintento no cobra dos veces.

- **Se elige por propiedad:** `PASSLY_PAGOS_PROVEEDOR=mercadopago`. Sin ella, el proveedor es el mock, así que la demo y el CI no dependen de red ni de credenciales. Hay un solo bean `ProveedorDePago` activo (`@ConditionalOnProperty`), y esto responde el criterio de revisión de abajo.
- **Mismo contrato de errores que el mock:** un `rejected` o un 400 por datos de tarjeta es un rechazo (402) y no cuenta como falla para el circuit breaker. Un 5xx, un 401, un timeout o la falta de red salen como excepción y la resiliencia los convierte en 503.
- **Credenciales** (`PASSLY_MERCADOPAGO_ACCESS_TOKEN` y `PASSLY_MERCADOPAGO_PUBLIC_KEY`): solo en `.env` o en el panel del deploy. Sin ellas, el backend no arranca con este proveedor. El access token viaja en el header `Authorization` y nunca se loguea.
- **No se tocó** `ConfirmacionDeCompra`, `VentaServiceImpl`, `PasarelaDePagoReal` ni nada de Ventas: el cambio de proveedor quedó entero dentro de `pagos`.
- **Límite conocido:** en producción la tarjeta se tokenizaría en el navegador (Card Form de MercadoPago.js) y el número no pasaría por el backend. Acá se tokeniza en el servidor porque el contrato de compra ya recibe la tarjeta; para el sandbox alcanza y el front no cambia.

La prueba de que el Port sirve: hasta PAS-29 Ventas cobraba con `PasarelaDePagoSimulada`. Se reemplazo por `PasarelaDePagoReal` y se borro la simulada **sin tocar `ConfirmacionDeCompra` ni `VentaServiceImpl`**. El Port tambien lo usa `CompraInvitadoService`.

### Facturacion (Port y Adapter SOAP, PAS-50)

> **Actualización 28/11 (PAS-50):** se cumplió lo previsto abajo. `ClienteAfipSoap` reemplazó a
> `ClienteAfipPendiente` como implementación de `ClienteAfip` sin tocar `FacturacionServiceImpl`, que es
> la prueba de que el Port sirve también del lado SOAP. El texto original queda como historia de la decisión.

- `facturacion.internal.negocio.ClienteAfip` es el Port: `solicitarFacturacion(idOrden)`.
- `ClienteAfipPendiente` es el adapter de hoy: solo deja un log. No simula una respuesta de AFIP. La factura queda en estado `PENDIENTE_AFIP`.
- El adapter SOAP (Spring Web Services + JAXB, con Fault y XXE) se agrega para el 30/11 como otra implementacion de `ClienteAfip`, sin tocar `FacturacionServiceImpl`.

## Consecuencias positivas

- Ventas se implemento y probo antes de que Pagos existiera.
- Cambiar de pasarela es cambiar una propiedad o escribir otro adapter.
- El contrato publico de Ventas no filtra tipos de Pagos.
- REST y SOAP quedan detras de la misma idea, cada uno en su componente.
- El adapter se prueba aislado (`PasarelaDePagoRealTest`, y `ProveedorMercadoPagoTest` contra un servidor HTTP simulado con los pedidos y respuestas de la API de Mercado Pago).

## Consecuencias negativas

- Hay mas tipos: dos `DatosDeTarjetaDTO` y dos `PagoRechazadoException` con el mismo nombre en modulos distintos. Hay que explicar por que no es duplicacion: cada uno es el contrato de su modulo.
- Hay dos niveles de adaptacion para el pago (Ventas -> Pagos -> proveedor). Es mas indireccion, pero cada nivel tiene una sola razon para cambiar.
- Mientras el adapter SOAP no exista, Facturacion no emite comprobantes reales.

## Evidencia en el repositorio

- `backend/src/main/java/com/passly/ventas/internal/negocio/PasarelaDePago.java` y `PasarelaDePagoReal.java`.
- `backend/src/main/java/com/passly/pagos/internal/negocio/PagoServiceImpl.java` y `pagos/internal/pasarelamock/MockPasarelaDePagoController.java`.
- `backend/src/main/java/com/passly/facturacion/internal/negocio/ClienteAfip.java` y `facturacion/internal/soap/ClienteAfipSoap.java` (PAS-50; `ClienteAfipPendiente` se borró).
- `backend/src/test/java/com/passly/ventas/internal/negocio/PasarelaDePagoRealTest.java`.
- `backend/src/main/java/com/passly/pagos/internal/ProveedorDePago.java`, `pagos/internal/proveedores/ProveedorMock.java` y `ProveedorMercadoPago.java` (PAS-62).
- `backend/src/test/java/com/passly/pagos/internal/proveedores/ProveedorMercadoPagoTest.java` y `SeleccionDeProveedorTest.java`. La demo contra el sandbox está en `docs/mercado-pago.md`.
- `docs/http/09-pagos.http`: 402 con tarjeta rechazada y 503 con pasarela caida.

## Criterio de revision

Revisar cuando se agregue el adapter SOAP de AFIP. El segundo proveedor de pago (PAS-62) ya resolvió cómo se elige el bean: por propiedad, con uno solo activo. Si algún día hicieran falta dos proveedores a la vez (por ejemplo, elegir según el medio de pago), pasar a un Strategy que reciba todos los `ProveedorDePago`.
