package com.passly.pagos.internal.negocio;

import com.passly.pagos.EstadoDePago;
import com.passly.pagos.PagoNoEncontradoException;
import com.passly.pagos.PagoRechazadoException;
import com.passly.pagos.PagoService;
import com.passly.pagos.PasarelaDePagoNoDisponibleException;
import com.passly.pagos.ReversionNoDisponibleException;
import com.passly.pagos.dto.ResultadoDeCobroDTO;
import com.passly.pagos.dto.ResultadoDeReversionDTO;
import com.passly.pagos.dto.SolicitudDeCobroDTO;
import com.passly.pagos.internal.ProveedorDePago;
import com.passly.pagos.internal.ResilienciaDePasarela;
import com.passly.pagos.internal.datos.Pago;
import com.passly.pagos.internal.datos.PagoRepository;
import org.springframework.stereotype.Service;

/**
 * Implementacion de {@link PagoService}: resiliencia y persistencia del cobro, sobre el Port
 * {@link ProveedorDePago}.
 *
 * <p><b>Package-private a proposito.</b> Spring la instancia igual por reflexion; los demas
 * componentes solo pueden inyectar {@link PagoService} (CLAUDE.md 4.3, regla 1).
 *
 * <p><b>No conoce al proveedor (PAS-62).</b> Le habla al Port {@link ProveedorDePago}: hoy el mock
 * HTTP o Mercado Pago, segun {@code passly.pagos.proveedor}. Lo que hace aca vale para los dos: la
 * resiliencia de {@link ResilienciaDePasarela}, persistir el intento y traducir el rechazo a
 * {@link PagoRechazadoException}.
 *
 * <p><b>Deliberadamente sin {@code @Transactional}.</b> El unico trabajo con la base es un
 * {@code save()} despues de que la llamada HTTP ya termino, y {@code SimpleJpaRepository.save()}
 * abre su propia transaccion corta para eso. Envolver todo el metodo en
 * {@code @Transactional} dejaria una conexion (y potencialmente una fila) tomada mientras se
 * espera una respuesta de red lenta — exactamente lo que CLAUDE.md 2 explica que hay que evitar
 * con AFIP, aplicado aca a la pasarela de pago.
 */
@Service
class PagoServiceImpl implements PagoService {

    private final ProveedorDePago proveedor;
    private final PagoRepository pagoRepository;
    private final PagoMapper mapper;
    private final ResilienciaDePasarela resiliencia;

    PagoServiceImpl(ProveedorDePago proveedor, PagoRepository pagoRepository, PagoMapper mapper,
                    ResilienciaDePasarela resiliencia) {
        this.proveedor = proveedor;
        this.pagoRepository = pagoRepository;
        this.mapper = mapper;
        this.resiliencia = resiliencia;
    }

    @Override
    public ResultadoDeCobroDTO cobrar(SolicitudDeCobroDTO solicitud) {
        // La caida la resuelve ResilienciaDePasarela (PAS-52): timeout de 5 s, reintento acotado,
        // circuit breaker y, como fallback, PasarelaDePagoNoDisponibleException. El rechazo de
        // negocio llega como un cobro no aprobado, sin excepcion, y no cuenta como falla.
        ProveedorDePago.Cobro cobro = resiliencia.cobrar(solicitud.referencia(), () -> proveedor.cobrar(solicitud));
        EstadoDePago estado = cobro.aprobado() ? EstadoDePago.APROBADO : EstadoDePago.RECHAZADO;

        // Se persiste el intento haya sido aprobado o rechazado: permite conciliar despues contra
        // el resumen de la pasarela, y deja evidencia de que hubo una llamada real, no una
        // respuesta enlatada. La llamada HTTP ya termino aca, asi que este guardado corre en su
        // propia transaccion corta, sin haber sostenido nada mientras se esperaba la red.
        Pago pago = pagoRepository.save(new Pago(
                solicitud.monto(),
                solicitud.moneda(),
                solicitud.referencia(),
                cobro.idTransaccion(),
                estado,
                cobro.fecha()
        ));

        if (estado == EstadoDePago.RECHAZADO) {
            throw new PagoRechazadoException(solicitud.referencia(), cobro.idTransaccion());
        }

        return mapper.aDTO(pago);
    }

    /**
     * Revierte un cobro previamente aprobado. Deliberadamente sin {@code @Transactional}: el
     * {@code findById} y el {@code save} son operaciones cortas propias de Spring Data, y la
     * llamada HTTP de por medio no puede sostener nada bloqueado mientras espera (CLAUDE.md 2),
     * mismo criterio que {@link #cobrar}.
     */
    @Override
    public ResultadoDeReversionDTO revertir(Long idPago) {
        Pago pago = pagoRepository.findById(idPago)
                .orElseThrow(() -> new PagoNoEncontradoException(idPago));

        if (pago.getEstado() != EstadoDePago.APROBADO) {
            throw new ReversionNoDisponibleException(idPago, pago.getEstado());
        }

        ProveedorDePago.Reversion reversion = resiliencia.revertir(pago.getReferencia(),
                () -> proveedor.revertir(pago.getIdTransaccionExterna(), pago.getReferencia()));
        pago.marcarComoRevertido(reversion.idReversion(), reversion.fecha());

        return mapper.aDTOReversion(pagoRepository.save(pago));
    }
}
