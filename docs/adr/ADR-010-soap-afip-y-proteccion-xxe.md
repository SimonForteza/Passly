# ADR-010: Integración SOAP con AFIP y protección contra XXE

- Estado: Aceptado
- Fecha: 2026-11-28
- Responsables: Equipo Passly (implementación: PAS-50)
- Alcance: `facturacion` (`ClienteAfip`, `ClienteAfipSoap`) y el mock `infra/afip-mock/`
- Tipo: Integración con un sistema legado

## Contexto

Cada orden pagada se factura ante AFIP, un sistema legado que expone SOAP con un contrato WSDL. La
consigna pide una integración SOAP real, con manejo de **SOAP Fault** y protección contra **XXE**
(entidades externas en XML). La factura sale de la cola `orden.pagada` (ADR-008, ADR-011), nunca
dentro de la compra.

## Fuerzas y restricciones

- No hay certificados de homologación de AFIP: se trabaja contra un mock con el mismo WSDL.
- Un rechazo fiscal (CUIT inválido) es una respuesta de negocio: no se reintenta. Una falla técnica
  (Fault de servidor, timeout) sí se reintenta.
- El XML que llega de afuera no es confiable: un DTD con entidades externas podría leer archivos
  del servidor o hacer pedidos a la red interna.

## Alternativas consideradas

### Armar el XML a mano con `HttpClient`

Sin dependencias, pero obliga a parsear y validar el sobre a mano, y es fácil olvidar
deshabilitar los DTD en algún parser. Descartada.

### Generar un cliente desde el WSDL con JAX-WS

Es lo clásico, pero agrega un runtime más y el control del parser queda escondido.

## Decisión

1. **Spring Web Services + JAXB** contra el WSDL `backend/src/main/resources/afip/afip.wsdl`.
   `ClienteAfipSoap` implementa el Port `ClienteAfip` (mismo patrón que la pasarela, ADR-004).
2. **XXE:** `Jaxb2Marshaller` con `setSupportDtd(false)` y `setProcessExternalEntities(false)`, y el
   proveedor SAAJ rechaza el DTD del sobre antes de llegar a JAXB. El mock también rechaza DTD.
3. **Fault:** un Fault de cliente con detalle `CuitInvalido` se traduce a `ClienteAfip.Rechazo`: la
   factura queda `RECHAZADA` con el motivo y el mensaje se confirma. Cualquier otro Fault, una
   respuesta con DTD o un CAE inválido son fallas técnicas: la transacción se revierte, el mensaje
   vuelve a la cola y, tras 3 entregas, va a la `DLQ`.
4. **Resiliencia:** timeout de 5 s y circuit breaker (ADR-012).
5. Mock en Python sin dependencias (`infra/afip-mock/server.py`), con TLS y modos `normal`,
   `negocio`, `tecnico` y `lento` para la demo.

## Consecuencias positivas

- El XXE se cierra en tres lugares y lo prueba un test.
- Un AFIP caído no afecta a la venta: la factura espera en la cola.
- Cambiar al AFIP real es cambiar URL y certificado, no código.

## Consecuencias negativas

- El mock no reproduce todo WSFE: solo la operación de autorización.
- Se necesita un certificado de confianza para el mock (Compose lo genera).

## Evidencia en el repositorio

- `facturacion/internal/soap/ClienteAfipSoap.java`, `facturacion/internal/negocio/ClienteAfip.java`.
- `MensajeriaIntegrationTest`: `rechazoFiscalPersisteUnMensajeLimpioSinReintentar`,
  `faultTecnicoRevierteLaFacturaYTerminaEnDlq` y `respuestaConDtdSeRechazaAntesDeAutorizar`.
- `infra/afip-mock/`, `docs/mensajeria.md`.

## Criterio de revisión

Revisar si se integra el AFIP real (certificado propio, WSAA para el token y más operaciones).
