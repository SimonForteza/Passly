package com.passly.pagos.internal.negocio;

import com.passly.pagos.EstadoDePago;
import com.passly.pagos.PagoNoEncontradoException;
import com.passly.pagos.PagoRechazadoException;
import com.passly.pagos.PasarelaDePagoNoDisponibleException;
import com.passly.pagos.ReversionNoDisponibleException;
import com.passly.pagos.dto.DatosDeTarjetaDTO;
import com.passly.pagos.dto.ResultadoDeCobroDTO;
import com.passly.pagos.dto.ResultadoDeReversionDTO;
import com.passly.pagos.dto.SolicitudDeCobroDTO;
import com.passly.pagos.internal.ProveedorDePago;
import com.passly.pagos.internal.ResilienciaDePasarela;
import com.passly.pagos.internal.datos.Pago;
import com.passly.pagos.internal.datos.PagoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * PAS-62: {@code PagoServiceImpl} le habla al Port {@link ProveedorDePago}, sin saber cual es.
 * Persiste cada intento, traduce el rechazo a {@link PagoRechazadoException} y pasa cada llamada
 * por {@link ResilienciaDePasarela}.
 */
class PagoServiceImplTest {

    private static final String REFERENCIA = "ref-1";
    private static final OffsetDateTime AHORA = OffsetDateTime.parse("2026-11-29T13:00:00-03:00");

    private final ProveedorDePago proveedor = mock(ProveedorDePago.class);
    private final PagoRepository pagos = mock(PagoRepository.class);
    private final ResilienciaDePasarela resiliencia = mock(ResilienciaDePasarela.class);
    private final PagoServiceImpl servicio = new PagoServiceImpl(proveedor, pagos, new PagoMapper(), resiliencia);

    @BeforeEach
    @SuppressWarnings("unchecked")
    void laResilienciaEjecutaLaLlamada() {
        when(resiliencia.cobrar(anyString(), any())).thenAnswer(i -> ((Supplier<Object>) i.getArgument(1)).get());
        when(resiliencia.revertir(anyString(), any())).thenAnswer(i -> ((Supplier<Object>) i.getArgument(1)).get());
        when(pagos.save(any(Pago.class))).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void unCobroAprobadoSePersisteYSeDevuelve() {
        when(proveedor.cobrar(any())).thenReturn(new ProveedorDePago.Cobro("mp-123", true, AHORA));

        ResultadoDeCobroDTO resultado = servicio.cobrar(solicitud());

        assertThat(resultado.estado()).isEqualTo(EstadoDePago.APROBADO);
        assertThat(resultado.idTransaccionExterna()).isEqualTo("mp-123");
        assertThat(resultado.monto()).isEqualByComparingTo("1500.50");
        assertThat(resultado.fechaProcesamiento()).isEqualTo(AHORA);
        verify(resiliencia).cobrar(eq(REFERENCIA), any());
    }

    @Test
    void unCobroRechazadoTambienSePersisteYDa402() {
        when(proveedor.cobrar(any())).thenReturn(new ProveedorDePago.Cobro("mp-987", false, AHORA));

        assertThatThrownBy(() -> servicio.cobrar(solicitud()))
                .isInstanceOf(PagoRechazadoException.class)
                .satisfies(e -> assertThat(((PagoRechazadoException) e).getIdTransaccionExterna()).isEqualTo("mp-987"));

        ArgumentCaptor<Pago> guardado = ArgumentCaptor.forClass(Pago.class);
        verify(pagos).save(guardado.capture());
        assertThat(guardado.getValue().getEstado()).isEqualTo(EstadoDePago.RECHAZADO);
        assertThat(guardado.getValue().getReferencia()).isEqualTo(REFERENCIA);
    }

    @Test
    void siElProveedorEstaCaidoNoSeGuardaNada() {
        doThrow(new PasarelaDePagoNoDisponibleException(
                REFERENCIA, PasarelaDePagoNoDisponibleException.Motivo.CAIDA, new RuntimeException()))
                .when(resiliencia).cobrar(anyString(), any());

        assertThatThrownBy(() -> servicio.cobrar(solicitud())).isInstanceOf(PasarelaDePagoNoDisponibleException.class);
        verify(pagos, never()).save(any());
    }

    @Test
    void revierteContraElProveedorConElIdDeSuTransaccion() {
        Pago aprobado = new Pago(new BigDecimal("1500.50"), "ARS", REFERENCIA, "mp-123", EstadoDePago.APROBADO, AHORA);
        when(pagos.findById(7L)).thenReturn(Optional.of(aprobado));
        when(proveedor.revertir("mp-123", REFERENCIA)).thenReturn(new ProveedorDePago.Reversion("mp-r-1", AHORA));

        ResultadoDeReversionDTO resultado = servicio.revertir(7L);

        assertThat(resultado.estado()).isEqualTo(EstadoDePago.REVERTIDO);
        assertThat(resultado.idTransaccionReversion()).isEqualTo("mp-r-1");
        assertThat(resultado.fechaReversion()).isEqualTo(AHORA);
        verify(resiliencia).revertir(eq(REFERENCIA), any());
    }

    @Test
    void noRevierteUnPagoQueNoEstaAprobado() {
        Pago rechazado = new Pago(BigDecimal.TEN, "ARS", REFERENCIA, "mp-9", EstadoDePago.RECHAZADO, AHORA);
        when(pagos.findById(8L)).thenReturn(Optional.of(rechazado));

        assertThatThrownBy(() -> servicio.revertir(8L)).isInstanceOf(ReversionNoDisponibleException.class);
        verify(proveedor, never()).revertir(anyString(), anyString());
    }

    @Test
    void unPagoInexistenteDa404() {
        when(pagos.findById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.revertir(9L)).isInstanceOf(PagoNoEncontradoException.class);
    }

    private static SolicitudDeCobroDTO solicitud() {
        return new SolicitudDeCobroDTO(new BigDecimal("1500.50"), "ARS", REFERENCIA,
                new DatosDeTarjetaDTO("4242424242424242", "APRO", "11/30", "123"));
    }
}
