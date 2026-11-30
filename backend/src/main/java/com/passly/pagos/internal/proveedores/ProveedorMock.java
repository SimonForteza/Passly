package com.passly.pagos.internal.proveedores;

import com.passly.pagos.dto.SolicitudDeCobroDTO;
import com.passly.pagos.internal.ProveedorDePago;
import com.passly.pagos.internal.RespuestaExternaDeCobro;
import com.passly.pagos.internal.RespuestaExternaDeReversion;
import com.passly.pagos.internal.SolicitudExternaDeCobro;
import com.passly.pagos.internal.SolicitudExternaDeReversion;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Adapter de {@link ProveedorDePago} contra el mock HTTP de la pasarela
 * ({@code internal.pasarelamock.MockPasarelaDePagoController}). Es el proveedor <b>por defecto</b>:
 * la demo, los tests y el CI no dependen de red ni de credenciales (PAS-62).
 *
 * <p>Le habla por HTTP real, con el {@code RestClient} de {@code ConfiguracionDePagos}, cuya URL
 * sale de {@code passly.pagos.pasarela.base-url}.
 */
@Component
// Rama de la demo: se elige con passly.pagos.proveedor-de-la-demo, fija en mock (application.yml).
@ConditionalOnProperty(name = "passly.pagos.proveedor-de-la-demo", havingValue = "mock", matchIfMissing = true)
class ProveedorMock implements ProveedorDePago {

    private static final String APROBADO_EXTERNO = "APPROVED";

    private final RestClient pasarelaDePago;

    ProveedorMock(RestClient pasarelaDePago) {
        this.pasarelaDePago = pasarelaDePago;
    }

    @Override
    public Cobro cobrar(SolicitudDeCobroDTO solicitud) {
        RespuestaExternaDeCobro respuesta = pasarelaDePago.post()
                .uri("/mock/pasarela-pago/cobros")
                .body(aContratoExterno(solicitud))
                .retrieve()
                .body(RespuestaExternaDeCobro.class);
        return new Cobro(respuesta.transactionId(), APROBADO_EXTERNO.equals(respuesta.status()),
                respuesta.processedAt());
    }

    @Override
    public Reversion revertir(String idTransaccion, String referencia) {
        RespuestaExternaDeReversion respuesta = pasarelaDePago.post()
                .uri("/mock/pasarela-pago/cobros/{id}/reversion", idTransaccion)
                .body(new SolicitudExternaDeReversion(referencia))
                .retrieve()
                .body(RespuestaExternaDeReversion.class);
        return new Reversion(respuesta.reversalId(), respuesta.processedAt());
    }

    @Override
    public String nombre() {
        return "mock";
    }

    /**
     * Traduce nuestro contrato al de la pasarela externa: el resto del sistema conoce
     * {@link SolicitudDeCobroDTO}, nunca el vocabulario propio del proveedor.
     */
    private static SolicitudExternaDeCobro aContratoExterno(SolicitudDeCobroDTO solicitud) {
        return new SolicitudExternaDeCobro(
                solicitud.monto(),
                solicitud.moneda(),
                solicitud.tarjeta().numero(),
                solicitud.tarjeta().titular(),
                solicitud.tarjeta().vencimiento(),
                solicitud.tarjeta().codigoSeguridad(),
                solicitud.referencia()
        );
    }
}
