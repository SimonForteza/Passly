package com.passly.pagos.internal.pasarelamock;

import com.passly.pagos.internal.RespuestaExternaDeCobro;
import com.passly.pagos.internal.SolicitudExternaDeCobro;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class MockPasarelaDePagoControllerTest {

    private final MockPasarelaDePagoController pasarela =
            new MockPasarelaDePagoController(Duration.ZERO, false, Duration.ZERO);

    @ParameterizedTest(name = "{0} con titular {1} -> {2}")
    @CsvSource({
            "5031755734530604, APRO, APPROVED",
            "5031755734530604, apro , APPROVED",
            "4509953566233704, APRO, APPROVED",
            "371180303257522, APRO, APPROVED",
            "5031755734530604, OTHE, DECLINED",
            "4509953566233704, FUND, DECLINED",
            "371180303257522, SECU, DECLINED",
            "5031755734530604, Juan Perez, DECLINED",
    })
    void lasTarjetasDelSandboxDeMercadoPagoDependenDelTitular(String tarjeta, String titular, String estado) {
        assertThat(cobrar(tarjeta, titular).status()).isEqualTo(estado);
    }

    @Test
    void lasTarjetasDeSiempreNoMiranElTitular() {
        assertThat(cobrar("4242424242424242", "OTHE").status()).isEqualTo("APPROVED");
        assertThat(cobrar("4000000000000002", "APRO").status()).isEqualTo("DECLINED");
    }

    @Test
    void laTarjetaDePasarelaCaidaSigueDando503() {
        assertThat(pasarela.cobrar(solicitud("4000000000000119", "APRO")).getStatusCode())
                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }

    private RespuestaExternaDeCobro cobrar(String tarjeta, String titular) {
        return pasarela.cobrar(solicitud(tarjeta, titular)).getBody();
    }

    private static SolicitudExternaDeCobro solicitud(String tarjeta, String titular) {
        return new SolicitudExternaDeCobro(new BigDecimal("15000.00"), "ARS", tarjeta, titular, "11/30", "123",
                "ref-prueba");
    }
}
