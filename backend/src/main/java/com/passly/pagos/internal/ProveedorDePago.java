package com.passly.pagos.internal;

import com.passly.pagos.dto.SolicitudDeCobroDTO;

import java.time.OffsetDateTime;

/**
 * <b>Port</b> de Pagos hacia el proveedor de pago concreto (PAS-62, ADR-004).
 *
 * <p>{@code PagoServiceImpl} solo conoce esta interfaz: le aplica la resiliencia
 * ({@link ResilienciaDePasarela}) y persiste el {@code Pago}. Cada Adapter traduce al vocabulario
 * de su proveedor:
 * <ul>
 *   <li>{@code proveedores.ProveedorMock}: el mock HTTP de {@code internal.pasarelamock}. Es el
 *       default, para que la demo y el CI no dependan de red ni de credenciales.</li>
 *   <li>{@code proveedores.ProveedorMercadoPago}: la API de Mercado Pago (sandbox).</li>
 * </ul>
 * Se elige con {@code passly.pagos.proveedor} ({@code mock} o {@code mercadopago}). Hay un solo
 * bean activo a la vez.
 *
 * <p><b>Contrato de errores</b>, igual para todos los adapters:
 * <ul>
 *   <li>Un rechazo de negocio (tarjeta rechazada) <b>no es una excepcion</b>: vuelve un
 *       {@link Cobro} con {@code aprobado = false}. Asi no cuenta como falla para el circuit
 *       breaker.</li>
 *   <li>Una caida tecnica (5xx, timeout, conexion rechazada) se deja salir como
 *       {@code RestClientException}: la traduce {@link ResilienciaDePasarela} a 503.</li>
 * </ul>
 *
 * <p>Es publica por la misma razon que {@link SolicitudExternaDeCobro}: la usan
 * {@code internal.negocio} e {@code internal.proveedores}, y la visibilidad de paquete de Java no
 * es jerarquica. Spring Modulith sigue impidiendo que otro modulo la importe.
 */
public interface ProveedorDePago {

    /** Cobra el importe. Nunca guarda ni loguea los datos de la tarjeta. */
    Cobro cobrar(SolicitudDeCobroDTO solicitud);

    /**
     * Revierte un cobro aprobado.
     *
     * @param idTransaccion el id que el proveedor le dio al cobro
     * @param referencia    la referencia propia del cobro, para conciliar y como clave de
     *                      idempotencia
     */
    Reversion revertir(String idTransaccion, String referencia);

    /** Nombre corto para logs y para el ADR: "mock", "mercadopago". */
    String nombre();

    /** Resultado de un cobro, ya traducido del vocabulario del proveedor. */
    record Cobro(String idTransaccion, boolean aprobado, OffsetDateTime fecha) {
    }

    /** Resultado de una reversion. */
    record Reversion(String idReversion, OffsetDateTime fecha) {
    }
}
