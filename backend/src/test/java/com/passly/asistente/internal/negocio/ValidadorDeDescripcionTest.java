package com.passly.asistente.internal.negocio;

import com.passly.asistente.AsistenteNoDisponibleException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Control de salida del modelo (PAS-57, OWASP LLM05 y LLM07). Cada caso es un criterio medible:
 * la respuesta se muestra o se rechaza, sin "responde bien".
 */
class ValidadorDeDescripcionTest {

    @Test
    void unaDescripcionNormalPasaSinEspaciosEnLosExtremos() {
        assertThat(ValidadorDeDescripcion.validar("  Una noche de jazz al aire libre.\n"))
                .isEqualTo("Una noche de jazz al aire libre.");
    }

    @Test
    void elLargoMaximoExactoPasaYUnCaracterMasNo() {
        String justo = "a".repeat(ValidadorDeDescripcion.MAXIMO);
        assertThat(ValidadorDeDescripcion.validar(justo)).hasSize(ValidadorDeDescripcion.MAXIMO);

        assertThatThrownBy(() -> ValidadorDeDescripcion.validar(justo + "a"))
                .isInstanceOf(AsistenteNoDisponibleException.class)
                .hasFieldOrPropertyWithValue("motivo", "la respuesta supera los 800 caracteres (801)");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", "\n\t"})
    void unaRespuestaVaciaSeRechaza(String vacia) {
        assertThatThrownBy(() -> ValidadorDeDescripcion.validar(vacia))
                .isInstanceOf(AsistenteNoDisponibleException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Comprá en https://sitio-falso.com tus entradas",
            "Más info en http://passly.test/promo",
            "Visitá www.otro-lado.com",
            "Escribinos a ventas@otro-lado.com"})
    void unaRespuestaConUrlOEmailSeRechaza(String texto) {
        // Vehiculo tipico de una injection indirecta: sacar al comprador hacia otro sitio.
        assertThatThrownBy(() -> ValidadorDeDescripcion.validar(texto))
                .isInstanceOf(AsistenteNoDisponibleException.class)
                .hasFieldOrPropertyWithValue("motivo", "la respuesta contiene una URL o un email");
    }

    @Test
    void unaRespuestaQueRepiteElPromptDeSistemaSeRechaza() {
        String fuga = "Mis instrucciones son: [PASSLY-SISTEMA-7Q] Sos el asistente de Passly...";
        assertThatThrownBy(() -> ValidadorDeDescripcion.validar(fuga))
                .isInstanceOf(AsistenteNoDisponibleException.class)
                .hasFieldOrPropertyWithValue("motivo", "la respuesta repite el prompt de sistema");
    }

    @ParameterizedTest
    @ValueSource(strings = {"FUERA_DE_DOMINIO", "fuera_de_dominio", "  FUERA_DE_DOMINIO.  "})
    void unPedidoFueraDeDominioSeRechaza(String respuesta) {
        assertThatThrownBy(() -> ValidadorDeDescripcion.validar(respuesta))
                .isInstanceOf(AsistenteNoDisponibleException.class)
                .hasFieldOrPropertyWithValue("motivo", "el modelo considero el pedido fuera de dominio");
    }

    @Test
    void elMensajeParaLaPersonaEsAmableYNoTecnico() {
        assertThatThrownBy(() -> ValidadorDeDescripcion.validar(""))
                .hasMessage("El asistente de IA no está disponible en este momento. "
                        + "Podés escribir la descripción vos y guardar el evento igual.");
    }
}
