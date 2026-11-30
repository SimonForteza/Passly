package com.passly.eventos.internal.web;

import com.passly.eventos.EventoService;
import com.passly.eventos.dto.AmpliarCupoRequest;
import com.passly.eventos.dto.CrearEventoRequest;
import com.passly.eventos.dto.CrearTipoEntradaRequest;
import com.passly.eventos.dto.DisponibilidadDTO;
import com.passly.eventos.dto.EditarEventoRequest;
import com.passly.eventos.dto.EditarTipoEntradaRequest;
import com.passly.eventos.dto.EventoDTO;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

/**
 * Traduce HTTP a llamadas sobre {@link EventoService}. Sin logica de dominio y sin conocer
 * entidades: solo trata con la interfaz de negocio y los DTOs (CLAUDE.md 4.5).
 *
 * <p><b>Sobre {@code idUsuarioActuante}:</b> es la identidad de quien opera, y viaja aparte de la
 * solicitud (nunca adentro), tal como {@link EventoService} lo pide. Desde PAS-6 sale de
 * {@link Authentication#getName()}: el {@code UserDetails} que arma el modulo {@code seguridad}
 * usa el id numerico como username (no el email), asi que este controller lo obtiene con un tipo
 * de Spring Security, sin depender de Usuarios para resolver email a id — dependencia que su
 * {@code package-info} no declara y que haria fallar el build.
 *
 * <p>Los endpoints de <b>lectura publica</b> no lo piden: la cartelera es de acceso libre, que es
 * justamente el punto de un marketplace.
 *
 * <p>Package-private: nada fuera de este paquete necesita nombrarla, Spring la registra igual
 * como bean {@code @RestController}.
 */
@RestController
class EventoController {

    private final EventoService eventoService;

    EventoController(EventoService eventoService) {
        this.eventoService = eventoService;
    }

    // 201 en el contrato OpenAPI (springdoc lo lee de aca); el ResponseEntity ya responde 201.
    @org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    @PostMapping("/api/eventos")
    @PreAuthorize("hasAnyRole('ORGANIZADOR','ADMIN')")
    ResponseEntity<EventoDTO> crearEvento(
            Authentication authentication,
            @Valid @RequestBody CrearEventoRequest solicitud
    ) {
        EventoDTO creado = eventoService.crearEvento(solicitud, idDelActuante(authentication));
        return ResponseEntity.created(URI.create("/api/eventos/" + creado.id())).body(creado);
    }

    /**
     * Detalle de un evento: es el destino del link compartible (PAS-25), asi que sigue siendo
     * {@code permitAll}. Lo que cambia segun quien pregunte es si un BORRADOR se ve o da 404.
     */
    /*
     * PAS-52: la respuesta lleva ETag con la revision del evento. Con If-None-Match igual, Spring
     * responde 304 sin cuerpo; no-cache obliga al navegador a revalidar siempre (el cupo cambia).
     */
    @GetMapping("/api/eventos/{id}")
    ResponseEntity<EventoDTO> consultarEvento(@PathVariable("id") Long id, Authentication authentication) {
        EventoDTO evento = esAnonimo(authentication)
                ? eventoService.consultarEventoPublico(id)
                : eventoService.consultarEvento(id, idDelActuante(authentication));
        return ResponseEntity.ok()
                .eTag(evento.revision())
                .cacheControl(CacheControl.noCache())
                .body(evento);
    }

    /**
     * Publicar una accion de negocio con reglas (valida fecha y cupos), no la escritura de un
     * campo: por eso {@code POST .../publicacion} y no {@code PATCH} con
     * {@code {"estado":"PUBLICADO"}}. Un PATCH habria sido igual de valido en REST puro, pero
     * comunica peor que se esta pidiendo una transicion, no un update.
     */
    @PostMapping("/api/eventos/{id}/publicacion")
    @PreAuthorize("hasAnyRole('ORGANIZADOR','ADMIN')")
    EventoDTO publicarEvento(@PathVariable("id") Long id, Authentication authentication) {
        return eventoService.publicarEvento(id, idDelActuante(authentication));
    }

    /**
     * Cancelar es una transicion de estado, como publicar: {@code POST .../cancelacion} y no un
     * {@code DELETE} — el evento no desaparece, sigue visible con su estado (PAS-35). Cancelar dos
     * veces responde 409.
     */
    @PostMapping("/api/eventos/{id}/cancelacion")
    @PreAuthorize("hasAnyRole('ORGANIZADOR','ADMIN')")
    EventoDTO cancelarEvento(@PathVariable("id") Long id, Authentication authentication) {
        return eventoService.cancelarEvento(id, idDelActuante(authentication));
    }

    /**
     * Cartelera publica, opcionalmente filtrada por productora.
     *
     * <p>El filtro es un {@code @RequestParam} opcional sobre la misma coleccion y no un endpoint
     * aparte: {@code /api/eventos?productora=1} sigue siendo "los eventos publicados", con un
     * criterio de seleccion encima. Un path distinto sugeriria que es otro recurso.
     */
    @GetMapping("/api/eventos")
    List<EventoDTO> listarEventosPublicados(
            @RequestParam(name = "productora", required = false) Long idProductora
    ) {
        return idProductora == null
                ? eventoService.listarEventosPublicados()
                : eventoService.listarEventosPublicadosDeProductora(idProductora);
    }

    /**
     * Backoffice de la productora: sus eventos, <b>incluidos los borradores</b>.
     *
     * <p>Es un sub-recurso de la productora porque lo que se pide es "los eventos de esta
     * productora", no "los eventos filtrados". La diferencia con el filtro de arriba no es de forma
     * sino de contenido y de permisos: aca hay borradores y hace falta gestionar la productora.
     *
     * <p>Que el path empiece con {@code /api/productoras} y lo sirva el controlador de Eventos no es
     * una inconsistencia: la URL describe la jerarquia del recurso, no que componente lo resuelve.
     * Los eventos son de Eventos aunque cuelguen de una productora.
     */
    @GetMapping("/api/productoras/{idProductora}/eventos")
    List<EventoDTO> listarEventosDeProductora(
            @PathVariable("idProductora") Long idProductora,
            Authentication authentication
    ) {
        return eventoService.listarEventosDeProductora(idProductora, idDelActuante(authentication));
    }

    @GetMapping("/api/tipos-entrada/{id}/disponibilidad")
    DisponibilidadDTO consultarDisponibilidad(@PathVariable("id") Long id) {
        return eventoService.consultarDisponibilidad(id);
    }

    /**
     * Edita los datos propios del evento. Solo vale con el evento en BORRADOR — el servicio
     * responde 409 si no (PAS-19).
     */
    @PutMapping("/api/eventos/{id}")
    @PreAuthorize("hasAnyRole('ORGANIZADOR','ADMIN')")
    ResponseEntity<EventoDTO> editarEvento(
            @PathVariable("id") Long id,
            Authentication authentication,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            @Valid @RequestBody EditarEventoRequest solicitud
    ) {
        // PAS-52: con If-Match, solo se edita si el ETag sigue vigente; si no, 412. Sin el header
        // se edita igual (compatibilidad con clientes viejos); la app web siempre lo manda.
        EventoDTO editado = eventoService.editarEvento(
                id, solicitud, idDelActuante(authentication), revisionesDe(ifMatch));
        return ResponseEntity.ok().eTag(editado.revision()).body(editado);
    }

    /**
     * Las revisiones de un {@code If-Match}: {@code "a"}, {@code W/"a"} o una lista separada por
     * comas. {@code *} acepta cualquiera, igual que no mandar el header.
     */
    static java.util.List<String> revisionesDe(String ifMatch) {
        if (ifMatch == null || ifMatch.isBlank() || ifMatch.trim().equals("*")) {
            return null;
        }
        return java.util.Arrays.stream(ifMatch.split(","))
                .map(String::trim)
                .map(etiqueta -> etiqueta.startsWith("W/") ? etiqueta.substring(2) : etiqueta)
                .map(etiqueta -> etiqueta.length() >= 2 && etiqueta.startsWith("\"") && etiqueta.endsWith("\"")
                        ? etiqueta.substring(1, etiqueta.length() - 1)
                        : etiqueta)
                .toList();
    }

    /**
     * Agrega un tipo de entrada nuevo al evento. A diferencia de {@link #editarEvento}, tambien
     * vale con el evento PUBLICADO (PAS-19).
     */
    // 201 en el contrato OpenAPI (springdoc lo lee de aca); el ResponseEntity ya responde 201.
    @org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    @PostMapping("/api/eventos/{id}/tipos-entrada")
    @PreAuthorize("hasAnyRole('ORGANIZADOR','ADMIN')")
    ResponseEntity<EventoDTO> agregarTipoEntrada(
            @PathVariable("id") Long id,
            Authentication authentication,
            @Valid @RequestBody CrearTipoEntradaRequest solicitud
    ) {
        EventoDTO actualizado = eventoService.agregarTipoEntrada(id, solicitud, idDelActuante(authentication));
        return ResponseEntity.created(URI.create("/api/eventos/" + id)).body(actualizado);
    }

    /**
     * Edita nombre, precio y cupo total de un tipo de entrada existente. Solo vale con el evento en
     * BORRADOR; para sumar cupo con el evento PUBLICADO esta
     * {@link #ampliarCupo(Long, Long, Authentication, AmpliarCupoRequest)} (PAS-19).
     */
    @PutMapping("/api/eventos/{id}/tipos-entrada/{idTipo}")
    @PreAuthorize("hasAnyRole('ORGANIZADOR','ADMIN')")
    EventoDTO editarTipoEntrada(
            @PathVariable("id") Long id,
            @PathVariable("idTipo") Long idTipo,
            Authentication authentication,
            @Valid @RequestBody EditarTipoEntradaRequest solicitud
    ) {
        return eventoService.editarTipoEntrada(id, idTipo, solicitud, idDelActuante(authentication));
    }

    /**
     * Suma cupo a un tipo de entrada existente: una accion de negocio (como
     * {@link #publicarEvento}), no la escritura de un campo — por eso {@code POST
     * .../ampliacion-de-cupo} en vez de un caso mas del PUT de arriba. Vale con el evento en
     * BORRADOR o PUBLICADO (PAS-19).
     */
    @PostMapping("/api/eventos/{id}/tipos-entrada/{idTipo}/ampliacion-de-cupo")
    @PreAuthorize("hasAnyRole('ORGANIZADOR','ADMIN')")
    EventoDTO ampliarCupo(
            @PathVariable("id") Long id,
            @PathVariable("idTipo") Long idTipo,
            Authentication authentication,
            @Valid @RequestBody AmpliarCupoRequest solicitud
    ) {
        return eventoService.ampliarCupo(id, idTipo, solicitud, idDelActuante(authentication));
    }

    /**
     * {@code seguridad} arma la autenticacion con el id numerico como nombre (el {@code sub} del
     * JWT, ver {@code ConvertidorDeJwtAAutenticacion}), asi que {@link Authentication#getName()} ya es el
     * id del actuante — sin resolverlo contra Usuarios, que este modulo no puede importar.
     */
    private static Long idDelActuante(Authentication authentication) {
        return Long.valueOf(authentication.getName());
    }

    /**
     * En un endpoint {@code permitAll} el anonimo puede llegar de dos formas segun como Spring
     * resuelva el parametro: {@code null}, o un {@link AnonymousAuthenticationToken} cuyo
     * {@code getName()} es {@code "anonymousUser"} — que {@link #idDelActuante} no puede parsear.
     * Las dos cuentan como anonimo.
     */
    static boolean esAnonimo(Authentication authentication) {
        return authentication == null
                || authentication instanceof AnonymousAuthenticationToken
                || !authentication.isAuthenticated();
    }
}
