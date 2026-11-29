package com.passly.seguridad.internal;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

/** PAS-53: las ventanas del rate limiting del login, con un reloj que se adelanta a mano. */
class LimitadorDeLoginTest {

    private final RelojManual reloj = new RelojManual();
    private final LimitadorDeLogin limitador = new LimitadorDeLogin(3, 5, Duration.ofMinutes(15), reloj);

    @Test
    void alLlegarAlMaximoBloqueaHastaQueVenceLaVentana() {
        for (int i = 0; i < 3; i++) {
            assertThat(limitador.bloqueo("1.1.1.1", "a@x")).isEmpty();
            limitador.registrarFalla("1.1.1.1", "a@x");
        }

        assertThat(limitador.bloqueo("1.1.1.1", "a@x")).contains(Duration.ofMinutes(15));
        reloj.avanzar(Duration.ofMinutes(10));
        assertThat(limitador.bloqueo("1.1.1.1", "a@x")).contains(Duration.ofMinutes(5));
        reloj.avanzar(Duration.ofMinutes(5));
        assertThat(limitador.bloqueo("1.1.1.1", "a@x")).isEmpty();
    }

    @Test
    void elEmailNoDistingueMayusculasNiEspacios() {
        for (int i = 0; i < 3; i++) {
            limitador.registrarFalla("1.1.1.1", i % 2 == 0 ? "A@X " : "a@x");
        }
        assertThat(limitador.bloqueo("1.1.1.1", "a@X")).isPresent();
    }

    @Test
    void unLoginCorrectoBorraLasFallasDeEsaCuentaPeroNoLasDeLaIp() {
        limitador.registrarFalla("1.1.1.1", "a@x");
        limitador.registrarFalla("1.1.1.1", "a@x");
        limitador.registrarExito("1.1.1.1", "a@x");
        limitador.registrarFalla("1.1.1.1", "a@x");
        limitador.registrarFalla("1.1.1.1", "a@x");
        assertThat(limitador.bloqueo("1.1.1.1", "a@x")).isEmpty();

        // Las 4 fallas siguen contando para la IP: una mas y se frena cualquier cuenta.
        limitador.registrarFalla("1.1.1.1", "b@x");
        assertThat(limitador.bloqueo("1.1.1.1", "c@x")).isPresent();
        assertThat(limitador.bloqueo("2.2.2.2", "c@x")).isEmpty();
    }

    @Test
    void laMismaCuentaDesdeOtraIpNoQuedaBloqueada() {
        for (int i = 0; i < 3; i++) {
            limitador.registrarFalla("1.1.1.1", "a@x");
        }
        assertThat(limitador.bloqueo("2.2.2.2", "a@x")).isEmpty();
    }

    private static final class RelojManual extends Clock {
        private Instant ahora = Instant.parse("2026-11-30T12:00:00Z");

        void avanzar(Duration duracion) {
            ahora = ahora.plus(duracion);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return ahora;
        }
    }
}
