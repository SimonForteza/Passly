package com.passly.pagos.internal;

import com.passly.pagos.PasarelaDePagoNoDisponibleException;
import com.passly.pagos.PasarelaDePagoNoDisponibleException.Motivo;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;

import java.net.ConnectException;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * PAS-52: el timeout, el reintento acotado y el circuit breaker de la pasarela, sin Spring ni red.
 * Tiempos cortos para que el test no tarde; en produccion el timeout es de 5 s (application.yml).
 */
class ResilienciaDePasarelaTest {

    private final ResilienciaDePasarela resiliencia = new ResilienciaDePasarela(
            Duration.ofMillis(200), 2, Duration.ofMillis(10), 4, 4, 50, Duration.ofSeconds(30));

    @AfterEach
    void apagar() {
        resiliencia.destroy();
    }

    @Test
    void unaPasarelaLentaSeCortaEnElTimeoutYNoSeReintenta() {
        AtomicInteger llamadas = new AtomicInteger();

        long inicio = System.nanoTime();
        assertThatThrownBy(() -> resiliencia.cobrar("ref", () -> {
            llamadas.incrementAndGet();
            dormir(2_000);
            return "tarde";
        }))
                .isInstanceOfSatisfying(PasarelaDePagoNoDisponibleException.class,
                        e -> assertThat(e.motivo()).isEqualTo(Motivo.TIMEOUT));

        assertThat(Duration.ofNanos(System.nanoTime() - inicio)).isLessThan(Duration.ofMillis(1_000));
        assertThat(llamadas).hasValue(1);
    }

    @Test
    void unaCaidaRapidaSeReintentaUnaVezYSiVuelveAndaNoHayFallback() {
        AtomicInteger llamadas = new AtomicInteger();

        String resultado = resiliencia.cobrar("ref", () -> {
            if (llamadas.incrementAndGet() == 1) {
                throw new HttpServerErrorException(HttpStatus.SERVICE_UNAVAILABLE);
            }
            return "aprobado";
        });

        assertThat(resultado).isEqualTo("aprobado");
        assertThat(llamadas).hasValue(2);
    }

    @Test
    void elReintentoEsAcotado() {
        AtomicInteger llamadas = new AtomicInteger();

        assertThatThrownBy(() -> resiliencia.cobrar("ref", () -> {
            llamadas.incrementAndGet();
            throw new ResourceAccessException("rechazada", new ConnectException("Connection refused"));
        }))
                .isInstanceOfSatisfying(PasarelaDePagoNoDisponibleException.class,
                        e -> assertThat(e.motivo()).isEqualTo(Motivo.CAIDA));

        assertThat(llamadas).hasValue(2);
    }

    @Test
    void conLaMitadDeLasLlamadasFallandoElCircuitoSeAbreYCortaSinLlamar() {
        for (int i = 0; i < 2; i++) {
            resiliencia.cobrar("ok-" + i, () -> "aprobado");
        }
        // Una llamada con reintento = 2 fallas registradas: 2 de 4 es el 50 %.
        assertThatThrownBy(() -> resiliencia.cobrar("caida", () -> {
            throw new HttpServerErrorException(HttpStatus.BAD_GATEWAY);
        }));
        assertThat(resiliencia.estadoDelCircuito()).isEqualTo(CircuitBreaker.State.OPEN);

        AtomicInteger llamadas = new AtomicInteger();
        assertThatThrownBy(() -> resiliencia.cobrar("ref", () -> {
            llamadas.incrementAndGet();
            return "no deberia llegar";
        }))
                .isInstanceOfSatisfying(PasarelaDePagoNoDisponibleException.class,
                        e -> assertThat(e.motivo()).isEqualTo(Motivo.CIRCUITO_ABIERTO));
        assertThat(llamadas).hasValue(0);
    }

    @Test
    void lasReversionesTienenSuPropioCircuito() {
        for (int i = 0; i < 2; i++) {
            resiliencia.cobrar("ok-" + i, () -> "aprobado");
        }
        assertThatThrownBy(() -> resiliencia.cobrar("caida", () -> {
            throw new HttpServerErrorException(HttpStatus.BAD_GATEWAY);
        }));
        assertThat(resiliencia.estadoDelCircuito()).isEqualTo(CircuitBreaker.State.OPEN);

        assertThat(resiliencia.revertir("ref", () -> "revertido")).isEqualTo("revertido");
    }

    @Test
    void soloLasFallasRapidasSonReintentables() {
        assertThat(ResilienciaDePasarela.esFallaRapida(new HttpServerErrorException(HttpStatus.SERVICE_UNAVAILABLE))).isTrue();
        assertThat(ResilienciaDePasarela.esFallaRapida(
                new ResourceAccessException("x", new ConnectException("refused")))).isTrue();
        assertThat(ResilienciaDePasarela.esFallaRapida(
                new ResourceAccessException("x", new java.net.SocketTimeoutException("Read timed out")))).isFalse();
        assertThat(ResilienciaDePasarela.esFallaRapida(new java.util.concurrent.TimeoutException())).isFalse();
    }

    private static void dormir(long milisegundos) {
        try {
            Thread.sleep(milisegundos);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
