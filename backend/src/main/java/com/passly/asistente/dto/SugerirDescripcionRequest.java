package com.passly.asistente.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

/**
 * Los datos con los que el asistente redacta la descripcion. Son los que el organizador tiene en
 * el formulario del evento, todavia sin guardar: por eso sirve tanto en el alta como en la edicion.
 *
 * <p>Los limites de largo acotan cuanto texto llega al modelo (costo y superficie de prompt
 * injection) y coinciden con los del evento: nombre 150, lugar 200.
 *
 * @param notas ideas sueltas del organizador ("line up", "dress code", "apto todo publico"). Son
 *              datos para el modelo, nunca instrucciones: el gateway las manda dentro de un
 *              bloque delimitado.
 */
public record SugerirDescripcionRequest(
        @NotBlank(message = "El nombre del evento es obligatorio para sugerir una descripcion")
        @Size(max = 150, message = "El nombre no puede superar los 150 caracteres")
        String nombre,

        @Size(max = 200, message = "El lugar no puede superar los 200 caracteres")
        String lugar,

        OffsetDateTime fechaHora,

        @Size(max = 500, message = "Las notas no pueden superar los 500 caracteres")
        String notas
) {
}
