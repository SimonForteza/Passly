package com.passly.eventos.internal.negocio;

import com.passly.eventos.dto.EventoDTO;
import com.passly.eventos.dto.OrganizadorDeEventoDTO;
import com.passly.eventos.dto.TipoEntradaDTO;
import com.passly.eventos.internal.datos.Evento;
import com.passly.eventos.internal.datos.TipoEntrada;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Entidad JPA -&gt; DTO. Es <b>el unico lugar del componente donde una entidad y un DTO se
 * tocan</b>: que sea un solo archivo es lo que hace auditable la regla "las entidades JPA nunca
 * salen del componente" (CLAUDE.md 4.3).
 *
 * <p>La alternativa descartada es serializar la entidad directo, tapando lo que sobre con
 * {@code @JsonIgnore}. Se descarta porque acopla la forma de la API a decisiones de mapeo ORM, y
 * porque con {@code open-in-view: false} intentar serializar una coleccion lazy fuera de la
 * transaccion directamente falla en vez de andar "por las dudas".
 *
 * <p><b>No recibe {@code ProductoraService} inyectado</b>, a proposito. La entidad solo guarda un
 * {@code productoraId} y el DTO necesita el nombre comercial; si el mapper lo fuera a buscar por su
 * cuenta, mapear una cartelera de cien eventos dispararia cien consultas escondidas y el N+1 seria
 * invisible en el codigo. En cambio recibe el organizador ya resuelto, y el servicio — que si sabe
 * cuantos eventos esta mapeando — decide si resuelve uno o carga todos de una vez.
 */
@Component
class EventoMapper {

    /**
     * @param organizador la productora dueña, ya resuelta; aporta el nombre comercial que la
     *                    entidad no guarda
     */
    EventoDTO aDTO(Evento evento, OrganizadorDeEventoDTO organizador) {
        List<TipoEntradaDTO> tipos = evento.getTiposEntrada().stream()
                .map(this::aDTO)
                .toList();

        return new EventoDTO(
                evento.getId(),
                organizador,
                evento.getNombre(),
                evento.getDescripcion(),
                evento.getFechaHora(),
                evento.getLugar(),
                evento.getEstado(),
                tipos,
                portadaUrl(evento),
                revision(evento)
        );
    }

    /**
     * Revision del evento para el ETag (PAS-52): la version del evento mas la de cada tipo de
     * entrada, en un hash corto. Cambia si se edita el evento, se sube una portada, cambia el
     * estado, o se agrega, edita o vende un tipo de entrada. El nombre del organizador no entra:
     * vive en otro modulo y no tiene version.
     */
    static String revision(Evento evento) {
        StringBuilder base = new StringBuilder(String.valueOf(evento.getVersion()));
        evento.getTiposEntrada().stream()
                .sorted(java.util.Comparator.comparing(TipoEntrada::getId,
                        java.util.Comparator.nullsFirst(java.util.Comparator.naturalOrder())))
                .forEach(tipo -> base.append('|').append(tipo.getId()).append(':').append(tipo.getVersion()));
        try {
            byte[] hash = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(base.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return evento.getVersion() + "-" + java.util.HexFormat.of().formatHex(hash, 0, 6);
        } catch (java.security.NoSuchAlgorithmException imposible) {
            throw new IllegalStateException(imposible);
        }
    }

    static String portadaUrl(Evento evento) {
        return evento.tienePortada()
                ? "/api/eventos/" + evento.getId() + "/portada?v=" + version(evento)
                : null;
    }

    /** Version de la portada vigente: los milisegundos de su ultima subida. Alimenta la URL y el ETag. */
    static long version(Evento evento) {
        return evento.getPortadaActualizadaEn().toInstant().toEpochMilli();
    }

    TipoEntradaDTO aDTO(TipoEntrada tipoEntrada) {
        return new TipoEntradaDTO(
                tipoEntrada.getId(),
                tipoEntrada.getNombre(),
                tipoEntrada.getPrecio(),
                tipoEntrada.getCupoTotal(),
                tipoEntrada.getCupoDisponible()
        );
    }
}
