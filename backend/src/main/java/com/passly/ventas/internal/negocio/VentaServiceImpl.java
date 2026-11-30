package com.passly.ventas.internal.negocio;

import com.passly.eventos.dto.DisponibilidadDTO;
import com.passly.eventos.EventoService;
import com.passly.usuarios.UsuarioService;
import com.passly.usuarios.dto.UsuarioDTO;
import com.passly.ventas.EntradaNoDisponibleException;
import com.passly.ventas.OrdenNoEncontradaException;
import com.passly.ventas.VentaService;
import com.passly.ventas.dto.AgregarItemRequest;
import com.passly.ventas.dto.CarritoDTO;
import com.passly.ventas.dto.CompradorDeOrdenDTO;
import com.passly.ventas.dto.DatosDeTarjetaDTO;
import com.passly.ventas.dto.ItemDeCarritoDTO;
import com.passly.ventas.dto.OrdenDTO;
import com.passly.ventas.internal.datos.Orden;
import com.passly.ventas.internal.datos.OrdenRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Implementacion de {@link VentaService}: el Facade de la compra (CLAUDE.md 4.9).
 *
 * <p><b>Package-private a proposito</b>, igual que {@code EventoServiceImpl} (CLAUDE.md 4.3,
 * regla 1).
 *
 * <p><b>Deliberadamente SIN {@code @Transactional} de clase.</b> Es la diferencia con
 * {@code EventoServiceImpl}, y no un descuido: {@link #confirmarCompra} tiene que cobrar
 * <i>antes</i> de tocar la base (CLAUDE.md 2), y si esta clase fuera transaccional, Spring
 * abririia la transaccion en la primera llamada al metodo — antes de que el codigo del metodo
 * llegue siquiera a la linea del cobro. El limite transaccional real vive en
 * {@link ConfirmacionDeCompra}, un bean aparte al que se llega recien despues de cobrar (ver su
 * Javadoc para el motivo exacto).
 */
@Service
class VentaServiceImpl implements VentaService {

    private final CarritoDeCompra carrito;
    private final EventoService eventoService;
    private final UsuarioService usuarioService;
    private final PasarelaDePago pasarelaDePago;
    private final ConfirmacionDeCompra confirmacionDeCompra;
    private final OrdenRepository ordenRepository;
    private final VentaMapper mapper;
    private final IntentosCompra intentosCompra;

    VentaServiceImpl(
            CarritoDeCompra carrito,
            EventoService eventoService,
            UsuarioService usuarioService,
            PasarelaDePago pasarelaDePago,
            ConfirmacionDeCompra confirmacionDeCompra,
            OrdenRepository ordenRepository,
            VentaMapper mapper,
            IntentosCompra intentosCompra
    ) {
        this.carrito = carrito;
        this.eventoService = eventoService;
        this.usuarioService = usuarioService;
        this.pasarelaDePago = pasarelaDePago;
        this.confirmacionDeCompra = confirmacionDeCompra;
        this.ordenRepository = ordenRepository;
        this.mapper = mapper;
        this.intentosCompra = intentosCompra;
    }

    @Override
    public CarritoDTO agregarItem(AgregarItemRequest solicitud, Long idComprador) {
        // El precio y el nombre se congelan aca, contra la misma consulta que va a usar
        // ServicioDeVentas para descontar cupo al confirmar (EventoService.consultarDisponibilidad):
        // el carrito nunca lee el esquema eventos por su cuenta.
        DisponibilidadDTO disponibilidad = exigirALaVenta(solicitud.idTipoEntrada());

        carrito.agregarItem(
                idComprador,
                disponibilidad.idTipoEntrada(),
                disponibilidad.idEvento(),
                disponibilidad.nombreTipoEntrada(),
                disponibilidad.precio(),
                solicitud.cantidad()
        );
        return carrito.verComo(idComprador);
    }

    @Override
    public CarritoDTO agregarItems(List<AgregarItemRequest> solicitudes, Long idComprador) {
        carrito.verComo(idComprador);
        java.util.Map<Long,Integer> cantidades=new java.util.LinkedHashMap<>();
        for (var solicitud : solicitudes) cantidades.merge(solicitud.idTipoEntrada(),solicitud.cantidad(),Integer::sum);
        var disponibilidad=cantidades.entrySet().stream().map(entrada -> {
            var dato=eventoService.consultarDisponibilidad(entrada.getKey());
            if (!dato.hayDisponibilidad() || dato.cupoDisponible()<entrada.getValue())
                throw new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.CONFLICT,"Cambió la disponibilidad. Revisá tu selección.");
            return dato;
        }).toList();
        for (var dato : disponibilidad) carrito.agregarItem(idComprador,dato.idTipoEntrada(),dato.idEvento(),
                dato.nombreTipoEntrada(),dato.precio(),cantidades.get(dato.idTipoEntrada()));
        return carrito.verComo(idComprador);
    }

    @Override
    public CarritoDTO verCarrito(Long idComprador) {
        return carrito.verComo(idComprador);
    }

    /**
     * El Facade de la compra, idempotente por {@code Idempotency-Key} (PAS-52).
     *
     * <ol>
     *   <li>Se registra el intento con la clave ({@link IntentosCompra}, en su propia transaccion).
     *       Si la clave ya tiene una orden, se devuelve esa misma orden: no se cobra de nuevo.</li>
     *   <li>Cualquier falla <b>antes</b> de que el cobro se apruebe (carrito vacio, entrada fuera
     *       de venta, rechazo de la tarjeta, pasarela lenta o caida) marca el intento FALLIDO. El
     *       carrito no se toca: el comprador reintenta con una clave nueva.</li>
     *   <li>Con el cobro aprobado, {@link ConfirmacionDeCompra} registra la orden y marca el
     *       intento CONFIRMADO en una sola transaccion.</li>
     * </ol>
     */
    @Override
    public OrdenDTO confirmarCompra(Long idComprador, DatosDeTarjetaDTO tarjeta, String claveIdempotencia) {
        String clave = validarClave(claveIdempotencia);
        Long ordenPrevia = intentosCompra.iniciar(clave, propietario(idComprador), huella(clave, tarjeta));
        if (ordenPrevia != null) {
            return mapper.aDTO(
                    ordenRepository.findWithItemsByIdAndCompradorId(ordenPrevia, idComprador)
                            .orElseThrow(() -> new OrdenNoEncontradaException(ordenPrevia)),
                    resolverComprador(idComprador));
        }

        List<ItemDeCarritoDTO> items;
        BigDecimal total;
        ComprobanteDeCobroDTO comprobante;
        try {
            // Lee el carrito SIN vaciarlo: si el cobro o la transaccion fallan mas abajo, el
            // comprador tiene que poder reintentar sin haber perdido su seleccion.
            items = carrito.itemsParaConfirmar(idComprador);
            total = carrito.total();

            // PAS-37: antes de cobrar, cada linea tiene que seguir a la venta. Si el evento se
            // cancelo mientras el carrito estaba abierto, se rechaza sin tocar la tarjeta. El
            // descontarCupo de ConfirmacionDeCompra sigue siendo la ultima barrera.
            items.forEach(item -> exigirALaVenta(item.idTipoEntrada()));

            // Fuera de cualquier transaccion de base de datos (CLAUDE.md 2 y 4.11): un externo
            // lento no puede mantener una fila bloqueada, y este cobro no es rollbackeable. La
            // referencia ante la pasarela es la propia Idempotency-Key.
            comprobante = pasarelaDePago.cobrar(total, clave, tarjeta);
        } catch (RuntimeException sinCobro) {
            intentosCompra.fallar(clave);
            throw sinCobro;
        }

        Orden orden;
        CompradorDeOrdenDTO comprador;
        try {
            comprador = resolverComprador(idComprador);
            orden = confirmacionDeCompra.confirmar(
                    comprador, clave, items, total, comprobante.id(), comprobante.autorizadoEn());
        } catch (RuntimeException fallaLaConfirmacion) {
            // El mismo problema de doble escritura que en la Obligatoria 2 resuelve la cola con
            // reintento (CLAUDE.md 2): el cobro ya se aprobo y la orden no se pudo registrar. Se
            // compensa best-effort; si revertir tambien fallara, el intento queda PROCESANDO (un
            // reintento con la misma clave responde "requiere conciliacion") y hay un 503.
            try {
                pasarelaDePago.revertir(comprobante.id());
            } catch (RuntimeException fallaLaReversion) {
                fallaLaConfirmacion.addSuppressed(fallaLaReversion);
                throw new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,
                        "El cobro fue aprobado, pero la compra necesita revisión. No vuelvas a pagar todavía.",
                        fallaLaConfirmacion);
            }
            intentosCompra.fallar(clave);
            throw fallaLaConfirmacion;
        }

        // Ya hay orden confirmada: nada de aca en adelante puede disparar la compensacion.
        carrito.vaciar(idComprador);
        return mapper.aDTO(orden, comprador);
    }

    private static String validarClave(String clave) {
        try {
            return UUID.fromString(clave).toString();
        } catch (IllegalArgumentException | NullPointerException noEsUuid) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST,
                    "El header Idempotency-Key tiene que ser un UUID.");
        }
    }

    /** Separa las claves de compradores con cuenta de las de invitados (que usan su sesion). */
    private static String propietario(Long idComprador) {
        return SeguridadEnlaces.hash("comprador:" + idComprador);
    }

    /**
     * Huella del pedido: la misma clave con otra tarjeta es otro pedido y da 409. Va mezclada con
     * la clave, asi el hash guardado no sirve para adivinar el numero de tarjeta. El codigo de
     * seguridad no entra.
     */
    private static String huella(String clave, DatosDeTarjetaDTO tarjeta) {
        return SeguridadEnlaces.hash(String.join("\n",
                clave, tarjeta.numero(), tarjeta.titular(), tarjeta.vencimiento()));
    }

    /**
     * {@code @Transactional(readOnly = true)}, a diferencia del resto de esta clase: sin ella, el
     * {@code EntityManager} que trajo la orden se cierra en cuanto {@code ordenRepository}
     * retorna, y {@code Orden.items} (lazy, como {@code TipoEntrada} en Eventos) explota con
     * {@code LazyInitializationException} apenas el mapper la toca. No contradice el "sin
     * {@code @Transactional} de clase" del Javadoc de la clase: esta anotacion no envuelve
     * ningun cobro, solo una lectura.
     */
    @Override
    @Transactional(readOnly = true)
    public OrdenDTO consultarOrden(Long idOrden, Long idComprador) {
        Orden orden = ordenRepository.findByIdAndCompradorId(idOrden, idComprador)
                .orElseThrow(() -> new OrdenNoEncontradaException(idOrden));
        return mapper.aDTO(orden, resolverComprador(idComprador));
    }

    @Override
    @Transactional(readOnly = true)
    public List<OrdenDTO> listarOrdenesDeComprador(Long idComprador) {
        CompradorDeOrdenDTO comprador = resolverComprador(idComprador);
        return ordenRepository.findByCompradorIdOrderByCreadaEnDesc(idComprador).stream()
                .map(orden -> mapper.aDTO(orden, comprador))
                .toList();
    }

    /**
     * PAS-37 (DEF-001): solo se vende lo que Eventos dice que esta a la venta.
     * {@code hayDisponibilidad} ya combina cupo y estado ({@code admiteVentas()}, solo
     * {@code PUBLICADO}, PAS-35), asi que Ventas no necesita conocer el estado del evento.
     */
    private DisponibilidadDTO exigirALaVenta(Long idTipoEntrada) {
        DisponibilidadDTO disponibilidad = eventoService.consultarDisponibilidad(idTipoEntrada);
        if (!disponibilidad.hayDisponibilidad()) {
            throw new EntradaNoDisponibleException(idTipoEntrada);
        }
        return disponibilidad;
    }

    private CompradorDeOrdenDTO resolverComprador(Long idComprador) {
        UsuarioDTO usuario = usuarioService.consultarUsuario(idComprador);
        return new CompradorDeOrdenDTO(usuario.id(), usuario.email(), usuario.nombre());
    }
}
