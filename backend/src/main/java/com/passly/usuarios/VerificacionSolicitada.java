package com.passly.usuarios;

/** Evento interno sin representación textual del token. */
public final class VerificacionSolicitada {
    private final String email;
    private final String token;
    public VerificacionSolicitada(String email, String token) { this.email = email; this.token = token; }
    public String email() { return email; }
    public String token() { return token; }
}
