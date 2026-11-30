package com.passly.eventos.internal.negocio;

import com.passly.eventos.EstadoEvento;
import com.passly.eventos.EventoCancelado;
import com.passly.eventos.EventoNoEncontradoException;
import com.passly.eventos.EventoService;
import com.passly.eventos.PortadaNoEncontradaException;
import com.passly.eventos.ProductoraNoGestionableException;
import com.passly.eventos.TipoEntradaNoEncontradoException;
import com.passly.eventos.dto.AmpliarCupoRequest;
import com.passly.eventos.dto.CrearEventoRequest;
import com.passly.eventos.dto.CrearTipoEntradaRequest;
import com.passly.eventos.dto.DescontarCupoRequest;
import com.passly.eventos.dto.DisponibilidadDTO;
import com.passly.eventos.dto.EditarEventoRequest;
import com.passly.eventos.dto.EditarTipoEntradaRequest;
import com.passly.eventos.dto.EventoDTO;
import com.passly.eventos.dto.OrganizadorDeEventoDTO;
import com.passly.eventos.dto.PortadaDTO;
import com.passly.eventos.internal.datos.Evento;
import com.passly.eventos.internal.datos.EventoRepository;
import com.passly.eventos.internal.datos.Portada;
import com.passly.eventos.internal.datos.PortadaRepository;
import com.passly.eventos.internal.datos.TipoEntrada;
import com.passly.eventos.internal.datos.TipoEntradaRepository;
import com.passly.productoras.ProductoraService;
import com.passly.productoras.dto.ProductoraDTO;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Implementacion de {@link EventoService}: las reglas del dominio y el limite transaccional.
 *
 * <p><b>Package-private a proposito.</b> Spring la instancia igual por reflexion; los demas
 * componentes solo pueden inyectar {@link EventoService}, sin poder nombrar esta clase concreta
 * (CLAUDE.md 4.3, regla 1).
 *
 * <p><b>Es el punto donde Eventos consume a Productoras</b>, para dos cosas distintas: autorizar las
 * operaciones de gestion y resolver el nombre comercial con el que se muestra cada fiesta. Esa
 * dependencia esta declarada en el {@code package-info} del modulo, y hasta que se la declaro el
 * build fallaba.
 */
@Service
@Transactional
class EventoServiceImpl implements EventoService {

    private final EventoRepository eventoRepository;
    private final TipoEntradaRepository tipoEntradaRepository;
    private final PortadaRepository portadaRepository;
    private final ProductoraService productoraService;
    private final EventoMapper mapper;
    private final ApplicationEventPublisher publicador;

    EventoServiceImpl(
            EventoRepository eventoRepository,
            TipoEntradaRepository tipoEntradaRepository,
            PortadaRepository portadaRepository,
            ProductoraService productoraService,
            EventoMapper mapper,
            ApplicationEventPublisher publicador
    ) {
        this.eventoRepository = eventoRepository;
        this.tipoEntradaRepository = tipoEntradaRepository;
        this.portadaRepository = portadaRepository;
        this.productoraService = productoraService;
        this.mapper = mapper;
        this.publicador = publicador;
    }

    @Override
    public EventoDTO crearEvento(CrearEventoRequest solicitud, Long idUsuarioActuante) {
        // Un id de productora inexistente tambien cae aca: puedeGestionarEventos da false. No hay
        // forma de crear un evento colgado de una productora que no existe.
        if (!productoraService.puedeGestionarEventos(solicitud.idProductora(), idUsuarioActuante)) {
            throw ProductoraNoGestionableException.alGestionar(
                    solicitud.idProductora(), idUsuarioActuante);
        }

        Evento evento = new Evento(
                solicitud.idProductora(),
                solicitud.nombre(),
                solicitud.descripcion(),
                solicitud.fechaHora(),
                solicitud.lugar()
        );

        for (CrearTipoEntradaRequest tipo : solicitud.tiposEntrada()) {
            evento.agregarTipoEntrada(
                    new TipoEntrada(tipo.nombre(), tipo.precio(), tipo.cupoTotal())
            );
        }

        return conOrganizador(eventoRepository.save(evento));
    }

    @Override
    @Transactional(readOnly = true)
    public EventoDTO consultarEventoPublico(Long idEvento) {
        Evento evento = buscarEvento(idEvento);
        if (evento.getEstado() == EstadoEvento.BORRADOR) {
            throw new EventoNoEncontradoException(idEvento);
        }
        return conOrganizador(evento);
    }

    @Override
    @Transactional(readOnly = true)
    public EventoDTO consultarEvento(Long idEvento, Long idUsuarioActuante) {
        Evento evento = buscarEvento(idEvento);
        // Misma regla que exigirGestionSobre, pero el "no gestiona" se traduce en 404 y no en
        // ProductoraNoGestionableException (403): el borrador ajeno no deberia confirmar que existe.
        if (evento.getEstado() == EstadoEvento.BORRADOR
                && !productoraService.puedeGestionarEventos(evento.getProductoraId(), idUsuarioActuante)) {
            throw new EventoNoEncontradoException(idEvento);
        }
        return conOrganizador(evento);
    }

    @Override
    public EventoDTO publicarEvento(Long idEvento, Long idUsuarioActuante) {
        Evento evento = buscarEvento(idEvento);
        exigirGestionSobre(evento, idUsuarioActuante);

        // La regla de negocio vive en el agregado (Evento.publicar() delega en su estado), no aca:
        // el servicio orquesta y autoriza, el estado del evento decide si la transicion es valida.
        evento.publicar();
        return conOrganizador(evento);
    }

    @Override
    public EventoDTO cancelarEvento(Long idEvento, Long idUsuarioActuante) {
        Evento evento = buscarEvento(idEvento);
        exigirGestionSobre(evento, idUsuarioActuante);

        // Igual que publicar: el servicio autoriza, el estado actual del evento decide.
        evento.cancelar();
        // HU-14 (PAS-54): Ventas lo escucha y encola el aviso a los compradores. El listener es
        // sincronico, asi que corre en esta misma transaccion: o se cancela y quedan encolados
        // los correos, o no pasa ninguna de las dos cosas.
        publicador.publishEvent(new EventoCancelado(
                evento.getId(), evento.getNombre(), evento.getFechaHora(), evento.getLugar()));
        return conOrganizador(evento);
    }

    @Override
    @Transactional(readOnly = true)
    public List<EventoDTO> listarEventosPublicados() {
        return conOrganizadores(
                eventoRepository.findByEstadoOrderByFechaHoraAsc(EstadoEvento.PUBLICADO));
    }

    @Override
    @Transactional(readOnly = true)
    public List<EventoDTO> listarEventosPublicadosDeProductora(Long idProductora) {
        return conOrganizadores(eventoRepository.findByEstadoAndProductoraIdOrderByFechaHoraAsc(
                EstadoEvento.PUBLICADO, idProductora));
    }

    @Override
    @Transactional(readOnly = true)
    public List<EventoDTO> listarEventosDeProductora(Long idProductora, Long idUsuarioActuante) {
        // Devuelve borradores, asi que exige gestion sobre la productora. Un id inexistente cae
        // aca tambien: puedeGestionarEventos da false.
        if (!productoraService.puedeGestionarEventos(idProductora, idUsuarioActuante)) {
            throw ProductoraNoGestionableException.alGestionar(idProductora, idUsuarioActuante);
        }
        return conOrganizadores(
                eventoRepository.findByProductoraIdOrderByFechaHoraAsc(idProductora));
    }

    @Override
    @Transactional(readOnly = true)
    public DisponibilidadDTO consultarDisponibilidad(Long idTipoEntrada) {
        TipoEntrada tipoEntrada = tipoEntradaRepository.findById(idTipoEntrada)
                .orElseThrow(() -> new TipoEntradaNoEncontradoException(idTipoEntrada));

        return new DisponibilidadDTO(
                tipoEntrada.getId(),
                tipoEntrada.getEvento().getId(),
                tipoEntrada.getNombre(),
                tipoEntrada.getPrecio(),
                tipoEntrada.getCupoDisponible(),
                // Un borrador o un cancelado no vende aunque le quede cupo (PAS-35).
                tipoEntrada.tieneCupo() && tipoEntrada.getEvento().admiteVentas()
        );
    }

    @Override
    public void descontarCupo(List<DescontarCupoRequest> lineas) {
        List<DescontarCupoRequest> ordenadas = lineas.stream()
                .sorted(Comparator.comparing(DescontarCupoRequest::idTipoEntrada))
                .toList();

        for (DescontarCupoRequest linea : ordenadas) {
            Evento evento = eventoRepository.findByTipoEntradaId(linea.idTipoEntrada())
                    .orElseThrow(() -> new TipoEntradaNoEncontradoException(linea.idTipoEntrada()));
            evento.descontarCupo(linea.idTipoEntrada(), linea.cantidad());
            // Flush por linea, no al final: si una linea posterior revienta, esta ya tiene que
            // haber llegado a la base para que el rollback de quien nos llama devuelva algo real.
            // Sin esto, la excepcion descarta el persistence context antes de que Hibernate haya
            // emitido el UPDATE, y "el rollback devolvio el cupo" seria una demo vacia.
            eventoRepository.flush();
        }
    }

    /*
     * Implementado aca y no como default de la interfaz: un metodo default no pasa por el proxy
     * de @Transactional y la edicion correria sin transaccion (LazyInitializationException).
     */
    @Override
    public EventoDTO editarEvento(Long idEvento, EditarEventoRequest solicitud, Long idUsuarioActuante) {
        return editarEvento(idEvento, solicitud, idUsuarioActuante, null);
    }

    @Override
    public EventoDTO editarEvento(Long idEvento, EditarEventoRequest solicitud, Long idUsuarioActuante,
                                  List<String> revisionesAceptadas) {
        Evento evento = buscarEvento(idEvento);
        exigirGestionSobre(evento, idUsuarioActuante);
        // PAS-52: despues de la autorizacion, para no confirmarle la revision a quien no gestiona.
        if (revisionesAceptadas != null) {
            String actual = EventoMapper.revision(evento);
            if (!revisionesAceptadas.contains(actual)) {
                throw new com.passly.eventos.PrecondicionFallidaException(idEvento, actual);
            }
        }

        evento.editarDatos(solicitud.nombre(), solicitud.descripcion(), solicitud.fechaHora(), solicitud.lugar());
        return conOrganizador(evento);
    }

    @Override
    public EventoDTO agregarTipoEntrada(
            Long idEvento, CrearTipoEntradaRequest solicitud, Long idUsuarioActuante) {
        Evento evento = buscarEvento(idEvento);
        exigirGestionSobre(evento, idUsuarioActuante);

        evento.sumarTipoEntrada(solicitud.nombre(), solicitud.precio(), solicitud.cupoTotal());
        // A diferencia de crearEvento, aca no hay un save() que dispare el INSERT del tipo de
        // entrada nuevo: evento ya es una entidad administrada, y Hibernate solo cascadea el
        // alta de un hijo nuevo al hacer flush. Sin este flush explicito, el DTO se arma con el
        // id todavia en null (la transaccion recien confirma, y flushea, al volver de este
        // metodo) y el 201 saldria con un tipo de entrada sin id utilizable.
        eventoRepository.flush();
        return conOrganizador(evento);
    }

    @Override
    public EventoDTO editarTipoEntrada(
            Long idEvento, Long idTipoEntrada, EditarTipoEntradaRequest solicitud, Long idUsuarioActuante) {
        Evento evento = buscarEvento(idEvento);
        exigirGestionSobre(evento, idUsuarioActuante);

        evento.editarTipoEntrada(idTipoEntrada, solicitud.nombre(), solicitud.precio(), solicitud.cupoTotal());
        return conOrganizador(evento);
    }

    @Override
    public EventoDTO ampliarCupo(
            Long idEvento, Long idTipoEntrada, AmpliarCupoRequest solicitud, Long idUsuarioActuante) {
        Evento evento = buscarEvento(idEvento);
        exigirGestionSobre(evento, idUsuarioActuante);

        evento.ampliarCupo(idTipoEntrada, solicitud.cantidad());
        return conOrganizador(evento);
    }

    @Override
    public EventoDTO cambiarPortada(Long idEvento, byte[] contenido, Long idUsuarioActuante) {
        Evento evento = buscarEvento(idEvento);
        exigirGestionSobre(evento, idUsuarioActuante);
        String tipo = ValidadorDePortada.tipoDe(contenido);

        // Primero el estado decide (cancelado -> 409), despues se escriben los bytes: un evento
        // cancelado no llega a guardar la imagen. Las dos escrituras van en esta misma transaccion.
        OffsetDateTime ahora = OffsetDateTime.now();
        evento.cambiarPortada(ahora);
        Portada portada = portadaRepository.findById(idEvento)
                .orElseGet(() -> new Portada(idEvento, contenido, tipo, ahora));
        portada.reemplazar(contenido, tipo, ahora);
        portadaRepository.save(portada);
        return conOrganizador(evento);
    }

    @Override
    public EventoDTO quitarPortada(Long idEvento, Long idUsuarioActuante) {
        Evento evento = buscarEvento(idEvento);
        exigirGestionSobre(evento, idUsuarioActuante);
        evento.quitarPortada();
        portadaRepository.deleteById(idEvento);
        return conOrganizador(evento);
    }

    @Override
    @Transactional(readOnly = true)
    public PortadaDTO obtenerPortadaPublica(Long idEvento) {
        Evento evento = buscarEvento(idEvento);
        if (evento.getEstado() == EstadoEvento.BORRADOR) {
            throw new EventoNoEncontradoException(idEvento);
        }
        return portadaDe(evento);
    }

    @Override
    @Transactional(readOnly = true)
    public PortadaDTO obtenerPortada(Long idEvento, Long idUsuarioActuante) {
        Evento evento = buscarEvento(idEvento);
        if (evento.getEstado() == EstadoEvento.BORRADOR
                && !productoraService.puedeGestionarEventos(evento.getProductoraId(), idUsuarioActuante)) {
            throw new EventoNoEncontradoException(idEvento);
        }
        return portadaDe(evento);
    }

    private PortadaDTO portadaDe(Evento evento) {
        if (!evento.tienePortada()) {
            throw new PortadaNoEncontradaException(evento.getId());
        }
        Portada portada = portadaRepository.findById(evento.getId())
                .orElseThrow(() -> new PortadaNoEncontradaException(evento.getId()));
        return new PortadaDTO(
                portada.getContenido(),
                portada.getTipoContenido(),
                EventoMapper.version(evento),
                evento.getEstado() != EstadoEvento.BORRADOR);
    }

    private Evento buscarEvento(Long idEvento) {
        return eventoRepository.findById(idEvento)
                .orElseThrow(() -> new EventoNoEncontradoException(idEvento));
    }

    /**
     * Guard de autorizacion sobre un evento existente.
     *
     * <p>Vive en el servicio y no en la entidad porque necesita preguntarle a Productoras quien
     * gestiona esa productora: conocimiento externo al agregado. {@code Evento.publicar()} si esta
     * en la entidad, porque sus tres reglas usan solo datos propios. Inyectar un servicio en una
     * entidad JPA la convertiria en un objeto de servicio con estado persistente.
     */
    private void exigirGestionSobre(Evento evento, Long idUsuarioActuante) {
        if (!productoraService.puedeGestionarEventos(
                evento.getProductoraId(), idUsuarioActuante)) {
            throw ProductoraNoGestionableException.alOperarSobreEvento(
                    evento.getId(), evento.getProductoraId(), idUsuarioActuante);
        }
    }

    /** Resuelve el organizador de un solo evento: una consulta. */
    private EventoDTO conOrganizador(Evento evento) {
        // PAS-52: el flush aplica el UPDATE y sube el @Version antes de mapear; si no, la
        // revision (ETag) de la respuesta seria la de antes del cambio y el proximo If-Match daria 412.
        eventoRepository.flush();
        ProductoraDTO productora = productoraService.consultarProductora(evento.getProductoraId());
        return mapper.aDTO(evento, new OrganizadorDeEventoDTO(
                productora.id(), productora.nombreComercial()));
    }

    /**
     * Resuelve el organizador de una lista de eventos con <b>una sola</b> consulta a Productoras,
     * en vez de una por evento.
     *
     * <p>Es la forma de que la cartelera no sea un N+1. Hoy el catalogo de productoras es chico y
     * traerlo entero es lo mas barato; cuando deje de serlo, la evolucion conocida es pedirle a
     * Productoras solo los ids que aparecen en la lista. Que el mapper reciba el organizador ya
     * resuelto es lo que hace que esta decision este a la vista en un solo lugar.
     */
    private List<EventoDTO> conOrganizadores(List<Evento> eventos) {
        Map<Long, ProductoraDTO> porId = productoraService.listarProductoras().stream()
                .collect(Collectors.toMap(ProductoraDTO::id, Function.identity()));

        return eventos.stream()
                .map(evento -> {
                    ProductoraDTO productora = porId.get(evento.getProductoraId());
                    return mapper.aDTO(evento, new OrganizadorDeEventoDTO(
                            productora.id(), productora.nombreComercial()));
                })
                .toList();
    }
}
