package com.passly.eventos;

import java.time.OffsetDateTime;

/**
 * Evento de dominio: un evento de Passly se cancelo (HU-14, PAS-54).
 *
 * <p>Lo publica {@code EventoServiceImpl.cancelarEvento} dentro de la misma transaccion que cambia
 * el estado. Lo escucha Ventas para avisarles por correo a los compradores. Eventos no conoce a
 * Ventas: si lo llamara directo, el grafo de modulos tendria un ciclo (Ventas ya depende de
 * Eventos), y {@code EstructuraDeModulosTest} lo rechazaria.
 *
 * <p>Lleva una foto de lo que el correo necesita mostrar, para que quien lo escuche no tenga que
 * volver a consultar el evento.
 */
public record EventoCancelado(Long idEvento, String nombre, OffsetDateTime fechaHora, String lugar) {
}
