package com.passly.tickets.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Snapshot de una linea de orden necesario para emitir tickets sin consultar Eventos.
 *
 * @param evento descripcion legible del evento (nombre, fecha y lugar) que arma quien emite.
 *               Opcional: Tickets no la guarda, solo la pasa en {@code ticket.emitido} para el
 *               mail de entradas (DEF-012).
 */
public record LineaDeEmisionDTO(
        @NotNull Long idEvento,
        @NotNull Long idTipoEntrada,
        @NotBlank String nombreTipoEntrada,
        @NotNull @Min(1) Integer cantidad,
        @Size(max = 300) String evento
) {
    public LineaDeEmisionDTO(Long idEvento, Long idTipoEntrada, String nombreTipoEntrada, Integer cantidad) {
        this(idEvento, idTipoEntrada, nombreTipoEntrada, cantidad, null);
    }
}
