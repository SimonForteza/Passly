package com.passly.eventos;

import com.passly.eventos.dto.AmpliarCupoRequest;
import com.passly.eventos.dto.CrearEventoRequest;
import com.passly.eventos.dto.CrearTipoEntradaRequest;
import com.passly.eventos.dto.DescontarCupoRequest;
import com.passly.eventos.dto.DisponibilidadDTO;
import com.passly.eventos.dto.EditarEventoRequest;
import com.passly.eventos.dto.EditarTipoEntradaRequest;
import com.passly.eventos.dto.EventoDTO;
import com.passly.eventos.dto.PortadaDTO;

import java.util.List;

/**
 * Contrato publico de <b>ServicioDeEventos</b>: alta, publicacion y consulta de eventos y sus
 * tipos de entrada.
 *
 * <p>Es la unica puerta de entrada al componente. La implementacion, las entidades JPA y los
 * repositorios viven en {@code internal} y no forman parte de este contrato; los demas
 * componentes inyectan esta interfaz y no pueden nombrar la clase concreta.
 *
 * <p><b>Posicion en el sistema:</b> Eventos depende de Productoras — para saber quien puede
 * gestionar los eventos de cada una y con que nombre comercial mostrarlos — y de nadie mas. La
 * dependencia esta declarada en el {@code package-info} del modulo y el build falla si aparece
 * cualquier otra. No depende de Usuarios: la identidad queda detras de Productoras, que ya resolvio
 * el cruce de roles al armar su padron.
 *
 * <p><b>Sobre el {@code idUsuarioActuante} de las operaciones de gestion:</b> es quien opera, y
 * viaja como parametro <i>aparte</i> de la solicitud, nunca adentro. Hoy la capa web lo saca de un
 * header temporal y con Spring Security saldra del principal autenticado — y este contrato no cambia
 * en esa migracion, justamente por estar separado.
 *
 * <p><b>No es un Facade.</b> Es una interfaz de servicio: no oculta la coordinacion de varios
 * subsistemas porque no hay ninguno que coordinar. El Facade del sistema es
 * {@code ServicioDeVentas}, que si orquesta Eventos, Usuarios, Pagos y Tickets.
 */
public interface EventoService {

    /**
     * Da de alta un evento con sus tipos de entrada, a nombre de la productora indicada en la
     * solicitud. Nace en {@link EstadoEvento#BORRADOR}: no aparece en la cartelera hasta que se lo
     * publique explicitamente.
     *
     * <p>Cada tipo de entrada arranca con {@code cupoDisponible == cupoTotal}.
     *
     * @param idUsuarioActuante quien opera; tiene que poder gestionar los eventos de esa productora
     * @throws ProductoraNoGestionableException si no puede gestionarla, o si la productora no existe
     */
    EventoDTO crearEvento(CrearEventoRequest solicitud, Long idUsuarioActuante);

    /**
     * Detalle de un evento para quien llega sin identidad: el link compartible (PAS-25).
     *
     * <p>Un {@link EstadoEvento#BORRADOR} se responde como si no existiera: es una fiesta que
     * todavia no se anuncio, y devolver "existe pero no podes verlo" ya filtraria que esta en
     * preparacion. Es el mismo criterio que las ordenes ajenas en Ventas (404 y no 403).
     *
     * <p>Lo que se oculta es solo el borrador, no "todo lo que no este publicado":
     * {@link EstadoEvento#CANCELADO} sigue visible porque ya fue publico — alguien pudo haber
     * comprado y tiene que poder ver el evento de su orden — y porque quien abre el link de una
     * fiesta cancelada necesita enterarse de eso, no leer "no existe". Un evento ya pasado tambien
     * sigue visible: la fecha no cambia el estado.
     *
     * @throws EventoNoEncontradoException si no existe o si esta en BORRADOR
     */
    EventoDTO consultarEventoPublico(Long idEvento);

    /**
     * Detalle de un evento para un usuario autenticado. Igual que {@link #consultarEventoPublico},
     * salvo que un {@link EstadoEvento#BORRADOR} si se devuelve cuando quien pregunta puede
     * gestionar la productora dueña — es lo que necesita el backoffice para editarlo.
     *
     * <p>Que no lo gestione no es un 403 sino el mismo 404 que ve un anonimo: para un organizador
     * de otra productora, el borrador ajeno tampoco existe.
     *
     * @param idUsuarioActuante quien pregunta
     * @throws EventoNoEncontradoException si no existe, o si es un BORRADOR que no gestiona
     */
    EventoDTO consultarEvento(Long idEvento, Long idUsuarioActuante);

    /**
     * Publica un evento: {@code BORRADOR -> PUBLICADO}.
     *
     * <p>Valida que el evento este en borrador, que su fecha sea futura y que tenga al menos un
     * tipo de entrada con cupo disponible.
     *
     * @param idUsuarioActuante quien opera; tiene que poder gestionar la productora dueña del evento
     * @throws EventoNoEncontradoException         si no existe
     * @throws ProductoraNoGestionableException    si el evento es de una productora que no gestiona
     * @throws TransicionDeEstadoInvalidaException si el estado o los datos no permiten publicarlo
     */
    EventoDTO publicarEvento(Long idEvento, Long idUsuarioActuante);

    /**
     * Cancela un evento: {@code BORRADOR -> CANCELADO} o {@code PUBLICADO -> CANCELADO} (PAS-35).
     *
     * <p>Un evento cancelado deja de aparecer en la cartelera, no admite ediciones ni ventas, y
     * sigue visible en su detalle publico. Los reintegros y el aviso a quienes ya compraron quedan
     * fuera de alcance (HU-14).
     *
     * @param idUsuarioActuante quien opera; tiene que poder gestionar la productora dueña del evento
     * @throws EventoNoEncontradoException         si no existe
     * @throws ProductoraNoGestionableException    si el evento es de una productora que no gestiona
     * @throws TransicionDeEstadoInvalidaException si el evento ya esta cancelado
     */
    EventoDTO cancelarEvento(Long idEvento, Long idUsuarioActuante);

    /**
     * Cartelera publica: los eventos en {@link EstadoEvento#PUBLICADO}, del mas proximo al mas
     * lejano. Los borradores y los cancelados no aparecen.
     */
    List<EventoDTO> listarEventosPublicados();

    /**
     * La cartelera publica de una sola productora: lo que ve el comprador cuando elige un
     * organizador. Solo eventos publicados, asi que no necesita identidad.
     */
    List<EventoDTO> listarEventosPublicadosDeProductora(Long idProductora);

    /**
     * Backoffice de la productora: <b>todos</b> sus eventos, incluidos los que estan en
     * {@link EstadoEvento#BORRADOR}.
     *
     * <p>Es la unica operacion de lectura que exige autorizacion, y por eso recibe quien pregunta:
     * el borrador de una fiesta todavia no anunciada es informacion comercial sensible. La cartelera
     * publica, en cambio, es de acceso libre.
     *
     * @param idUsuarioActuante quien opera; tiene que poder gestionar los eventos de esa productora
     * @throws ProductoraNoGestionableException si no puede gestionarla, o si la productora no existe
     */
    List<EventoDTO> listarEventosDeProductora(Long idProductora, Long idUsuarioActuante);

    /**
     * Precio y cupo disponible de un tipo de entrada.
     *
     * <p>{@code hayDisponibilidad} es {@code false} si no queda cupo <b>o</b> si el evento no
     * admite ventas en su estado (borrador o cancelado, PAS-35).
     *
     * <p>Es la operacion que va a consumir {@code ServicioDeVentas} antes de retener entradas.
     * Existe para que ningun otro componente necesite leer el esquema {@code eventos}
     * directamente.
     *
     * @throws TipoEntradaNoEncontradoException si no existe
     */
    DisponibilidadDTO consultarDisponibilidad(Long idTipoEntrada);

    /**
     * Descuenta cupo de una o mas lineas, cada una identificada por su tipo de entrada. Pensada
     * para {@code ServicioDeVentas.confirmarCompra}: un solo cruce de frontera por toda la
     * compra, no uno por linea.
     *
     * <p>Se aplican <b>ordenadas por {@code idTipoEntrada}</b>, para que dos confirmaciones
     * concurrentes que comparten lineas las toquen siempre en el mismo orden y no se
     * deadlockeen entre si esperandose en orden inverso.
     *
     * <p>Si una linea falla, las anteriores <b>ya quedaron escritas</b> (no hay pre-validacion
     * de todo el lote): es la transaccion que envuelve a quien llama la que decide si eso se
     * revierte. Descontar sin pre-validar es deliberado — es la ultima linea de defensa contra
     * la carrera entre compras concurrentes, y pre-validar todo el lote la volveria inutil.
     *
     * @throws TipoEntradaNoEncontradoException si alguna linea no corresponde a un tipo de entrada real
     * @throws CupoInsuficienteException        si alguna linea pide mas de lo disponible
     */
    void descontarCupo(List<DescontarCupoRequest> lineas);

    /**
     * Edita los datos propios de un evento (nombre, descripcion, fecha/hora, lugar).
     *
     * <p>Solo valida mientras el evento esta en {@link EstadoEvento#BORRADOR}: publicado, esos
     * datos ya son la cartelera que alguien vio o compro (PAS-19).
     *
     * @param idUsuarioActuante quien opera; tiene que poder gestionar la productora dueña del evento
     * @throws EventoNoEncontradoException si no existe
     * @throws ProductoraNoGestionableException si el evento es de una productora que no gestiona
     * @throws EdicionDeEventoInvalidaException si el evento no esta en BORRADOR
     */
    EventoDTO editarEvento(Long idEvento, EditarEventoRequest solicitud, Long idUsuarioActuante);

    /**
     * Igual que {@link #editarEvento(Long, EditarEventoRequest, Long)}, con precondicion (PAS-52):
     * solo edita si la revision actual del evento ({@code EventoDTO.revision}, el ETag) es una de
     * las aceptadas. Es el {@code If-Match} de HTTP.
     *
     * @param revisionesAceptadas las revisiones del {@code If-Match}; {@code null} = sin precondicion
     * @throws PrecondicionFallidaException si la revision actual no es ninguna de las aceptadas
     */
    EventoDTO editarEvento(Long idEvento, EditarEventoRequest solicitud, Long idUsuarioActuante,
                           List<String> revisionesAceptadas);

    /**
     * Agrega un tipo de entrada nuevo a un evento existente, con todo su cupo libre.
     *
     * <p>A diferencia de {@link #editarEvento}, esto se admite tanto en {@code BORRADOR} como en
     * {@code PUBLICADO}: sumar una opcion nueva no perjudica a nadie que ya compro (PAS-19).
     *
     * @param idUsuarioActuante quien opera; tiene que poder gestionar la productora dueña del evento
     * @throws EventoNoEncontradoException si no existe
     * @throws ProductoraNoGestionableException si el evento es de una productora que no gestiona
     * @throws EdicionDeEventoInvalidaException si el evento esta CANCELADO, o si ya existe un tipo
     *         de entrada con ese nombre en el evento
     */
    EventoDTO agregarTipoEntrada(Long idEvento, CrearTipoEntradaRequest solicitud, Long idUsuarioActuante);

    /**
     * Edita nombre, precio y cupo total de un tipo de entrada existente.
     *
     * <p>Solo valida con el evento en {@link EstadoEvento#BORRADOR}, igual que
     * {@link #editarEvento} — publicado, para sumar cupo esta {@link #ampliarCupo}, que si admite
     * ese estado (PAS-19). Bajar el cupo total por debajo de lo ya vendido es invalido.
     *
     * @param idUsuarioActuante quien opera; tiene que poder gestionar la productora dueña del evento
     * @throws EventoNoEncontradoException si el evento no existe
     * @throws TipoEntradaNoEncontradoException si el tipo de entrada no es de ese evento
     * @throws ProductoraNoGestionableException si el evento es de una productora que no gestiona
     * @throws EdicionDeEventoInvalidaException si el evento no esta en BORRADOR, si el nuevo cupo
     *         total es menor a lo ya vendido, o si el nombre ya lo usa otro tipo de entrada del
     *         mismo evento
     */
    EventoDTO editarTipoEntrada(
            Long idEvento, Long idTipoEntrada, EditarTipoEntradaRequest solicitud, Long idUsuarioActuante);

    /**
     * Suma cupo a un tipo de entrada existente: accion de negocio, no una escritura de campo —
     * por eso tiene endpoint propio en vez de ser un caso mas de {@link #editarTipoEntrada}
     * (PAS-19). Se admite con el evento en {@code BORRADOR} o {@code PUBLICADO}.
     *
     * @param idUsuarioActuante quien opera; tiene que poder gestionar la productora dueña del evento
     * @throws EventoNoEncontradoException si el evento no existe
     * @throws TipoEntradaNoEncontradoException si el tipo de entrada no es de ese evento
     * @throws ProductoraNoGestionableException si el evento es de una productora que no gestiona
     * @throws EdicionDeEventoInvalidaException si el evento esta CANCELADO
     */
    EventoDTO ampliarCupo(
            Long idEvento, Long idTipoEntrada, AmpliarCupoRequest solicitud, Long idUsuarioActuante);

    /**
     * Sube o reemplaza la portada de un evento (PAS-47). Se admite con el evento en
     * {@code BORRADOR} o {@code PUBLICADO}: cambiar la imagen no perjudica a quien ya compro.
     *
     * <p>El tipo de la imagen se detecta de los primeros bytes del archivo, no del header que manda
     * el cliente.
     *
     * @param contenido los bytes del archivo subido
     * @param idUsuarioActuante quien opera; tiene que poder gestionar la productora dueña del evento
     * @throws EventoNoEncontradoException si no existe
     * @throws ProductoraNoGestionableException si el evento es de una productora que no gestiona
     * @throws ArchivoDePortadaInvalidoException si no es JPEG, PNG o WebP, o supera 2 MB
     * @throws EdicionDeEventoInvalidaException si el evento esta CANCELADO
     */
    EventoDTO cambiarPortada(Long idEvento, byte[] contenido, Long idUsuarioActuante);

    /**
     * Quita la portada: la cartelera vuelve a mostrar el respaldo con el nombre. Mismas reglas
     * que {@link #cambiarPortada}. Quitar una portada que no existe no es un error.
     */
    EventoDTO quitarPortada(Long idEvento, Long idUsuarioActuante);

    /**
     * La portada para el publico. La de un borrador no existe para el publico (404), con el mismo
     * criterio que {@link #consultarEventoPublico}.
     *
     * @throws EventoNoEncontradoException si no existe o es un borrador
     * @throws PortadaNoEncontradaException si el evento no tiene portada
     */
    PortadaDTO obtenerPortadaPublica(Long idEvento);

    /**
     * La portada para quien esta autenticado: ademas de lo publico, quien gestiona la productora ve
     * la de sus borradores (para la vista previa al editar).
     */
    PortadaDTO obtenerPortada(Long idEvento, Long idUsuarioActuante);
}
