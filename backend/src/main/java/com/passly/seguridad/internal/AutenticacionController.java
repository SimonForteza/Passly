package com.passly.seguridad.internal;

import com.passly.usuarios.dto.UsuarioDTO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import java.time.Instant;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code POST /api/auth/login}: canjea email + contraseña por un JWT (PAS-33).
 *
 * <p>Es publico ({@code permitAll} en {@link ConfiguracionDeSeguridad}). Responde el token, cuando
 * vence y el {@link UsuarioDTO} del titular, que es lo que el frontend necesitaba pedirle a
 * {@code GET /api/usuarios/me} con HTTP Basic. Credenciales invalidas: 401 en
 * {@code ProblemDetail}, con el mismo mensaje exista o no la cuenta.
 *
 * <p>PAS-53: demasiados intentos fallidos dan <b>429</b> con {@code Retry-After}
 * ({@link LimitadorDeLogin}).
 */
@RestController
@RequestMapping("/api/auth")
class AutenticacionController {

    private final ServicioDeLogin servicioDeLogin;
    private final LimitadorDeLogin limitador;

    AutenticacionController(ServicioDeLogin servicioDeLogin, LimitadorDeLogin limitador) {
        this.servicioDeLogin = servicioDeLogin;
        this.limitador = limitador;
    }

    @PostMapping("/login")
    RespuestaDeLogin iniciarSesion(@Valid @RequestBody SolicitudDeLogin solicitud, HttpServletRequest request) {
        String ip = request.getRemoteAddr();
        String email = solicitud.email().trim();
        limitador.bloqueo(ip, email).ifPresent(espera -> {
            throw new DemasiadosIntentos(espera);
        });
        ServicioDeLogin.SesionIniciada sesion;
        try {
            sesion = servicioDeLogin.iniciarSesion(email, solicitud.password());
        } catch (ResponseStatusException rechazo) {
            if (rechazo.getStatusCode().value() == HttpStatus.UNAUTHORIZED.value()) {
                limitador.registrarFalla(ip, email);
            }
            throw rechazo;
        }
        limitador.registrarExito(ip, email);
        return new RespuestaDeLogin(sesion.token(), "Bearer", sesion.expiraEn(), sesion.usuario());
    }

    @ExceptionHandler(DemasiadosIntentos.class)
    ResponseEntity<ProblemDetail> demasiadosIntentos(DemasiadosIntentos e) {
        // Redondeado para arriba: un Retry-After de 0 invitaria a reintentar en el acto.
        long segundos = Math.max(1, (e.espera.toMillis() + 999) / 1000);
        long minutos = Math.max(1, (segundos + 59) / 60);
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS,
                "Demasiados intentos fallidos de inicio de sesión. Esperá " + minutos
                        + (minutos == 1 ? " minuto" : " minutos") + " y volvé a intentar.");
        problema.setTitle("Demasiados intentos");
        problema.setProperty("reintentarEnSegundos", segundos);
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(segundos))
                .body(problema);
    }

    static final class DemasiadosIntentos extends RuntimeException {
        private final transient Duration espera;

        DemasiadosIntentos(Duration espera) {
            super("Demasiados intentos de login", null, false, false);
            this.espera = espera;
        }
    }

    /**
     * El tope de 72 caracteres es el mismo de {@code CrearUsuarioRequest}: BCrypt no considera mas
     * alla de 72 bytes, y una contraseña mas larga no puede haberse registrado.
     */
    record SolicitudDeLogin(
            @NotBlank(message = "El email es obligatorio") String email,
            @NotBlank(message = "La contraseña es obligatoria")
            @Size(max = 72, message = "La contraseña no puede superar los 72 caracteres") String password
    ) {
    }

    record RespuestaDeLogin(String token, String tipo, Instant expiraEn, UsuarioDTO usuario) {
    }
}
