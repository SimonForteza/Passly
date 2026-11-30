package com.passly.tickets;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;

/** Entradas de una misma emisión. El tópico transporta huellas, no los QR que habilitan el ingreso. */
public record TicketEmitido(Long idOrden, Long idComprador, List<Entrada> entradas) {
    public TicketEmitido {
        Objects.requireNonNull(idOrden);
        entradas = List.copyOf(entradas);
        if (entradas.isEmpty()) {
            throw new IllegalArgumentException("La emisión debe incluir al menos una entrada");
        }
    }

    /** {@code evento}: descripcion legible para el mail de entradas; puede faltar (mensajes viejos). */
    public record Entrada(Long idTicket, Long idEvento, String huellaQr, String evento) {
        public Entrada(Long idTicket, Long idEvento, String huellaQr) {
            this(idTicket, idEvento, huellaQr, null);
        }

        public Entrada {
            Objects.requireNonNull(idTicket);
            Objects.requireNonNull(idEvento);
            Objects.requireNonNull(huellaQr);
            if (huellaQr.length() != 64) {
                throw new IllegalArgumentException("Huella QR invalida");
            }
        }
    }

    public static String huella(String contenidoQr) {
        try {
            byte[] bytes = contenidoQr.getBytes(StandardCharsets.UTF_8);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }
}
