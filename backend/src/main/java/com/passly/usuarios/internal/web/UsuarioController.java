package com.passly.usuarios.internal.web;

import com.passly.usuarios.UsuarioService;
import com.passly.usuarios.dto.CrearUsuarioRequest;
import com.passly.usuarios.dto.UsuarioDTO;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

/**
 * Traduce HTTP a llamadas sobre {@link UsuarioService}. Sin logica de dominio y sin conocer la
 * entidad: solo trata con la interfaz de negocio y los DTOs (CLAUDE.md 4.5).
 *
 * <p>Package-private: nada fuera de este paquete necesita nombrarla, Spring la registra igual
 * como bean {@code @RestController}.
 */
@RestController
class UsuarioController {

    private final UsuarioService usuarioService;

    UsuarioController(UsuarioService usuarioService) {
        this.usuarioService = usuarioService;
    }

    record Confirmacion(@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max = 43) String token) {}

    @org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    @PostMapping("/api/usuarios/verificar-email")
    ResponseEntity<Void> verificarEmail(@Valid @RequestBody Confirmacion solicitud) {
        if (!usuarioService.confirmarEmail(solicitud.token())) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST, "El enlace no es válido o venció.");
        }
        return ResponseEntity.noContent().build();
    }

    // El alta es publica solo para COMPRADOR; los demas roles los da de alta un ADMIN autenticado.
    // El "rol != null" es defensa en profundidad: un rol nulo ya cae en 400 por @NotNull (la
    // validacion de @RequestBody corre antes que este chequeo), pero evita un NPE en el SpEL si
    // alguna vez la validacion no se aplicara.
    // 201 en el contrato OpenAPI (springdoc lo lee de aca); el ResponseEntity ya responde 201.
    @org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    @PostMapping("/api/usuarios")
    @PreAuthorize("#solicitud.rol != null and (#solicitud.rol.name() == 'COMPRADOR' or hasRole('ADMIN'))")
    ResponseEntity<UsuarioDTO> registrarUsuario(@Valid @RequestBody CrearUsuarioRequest solicitud) {
        UsuarioDTO creado = usuarioService.registrarCompradorPublico(solicitud);
        return ResponseEntity.created(URI.create("/api/usuarios/" + creado.id())).body(creado);
    }

    /**
     * El usuario que opera ("quien soy"). Habilita el login del frontend (PAS-15): con HTTP Basic
     * puro no hay endpoint que devuelva el {@link UsuarioDTO} a partir de email+clave sin conocer el
     * id de antemano, y esta operacion cierra esa brecha leyendo el id del propio principal.
     *
     * <p>No lleva {@code @PreAuthorize}: el filter chain ya exige estar autenticado para todo lo que
     * no es publico (CLAUDE.md 4.11), asi que un anonimo recibe 401 antes de entrar aca y siempre
     * hay un {@code Authentication} cuando este metodo corre. Va antes de {@code /{id}} por claridad,
     * pero no por necesidad: Spring da precedencia al segmento literal {@code me} sobre la variable.
     */
    @GetMapping("/api/usuarios/me")
    UsuarioDTO consultarUsuarioActual(Authentication authentication) {
        return usuarioService.consultarUsuario(idDelActuante(authentication));
    }

    /**
     * PAS-53 (BOLA): solo el propio usuario o un ADMIN. Antes cualquier cuenta autenticada podia
     * recorrer los ids y leer el email, el nombre y el rol de todas las demas.
     */
    @GetMapping("/api/usuarios/{id}")
    @PreAuthorize("hasRole('ADMIN') or #id.equals(T(java.lang.Long).valueOf(authentication.name))")
    UsuarioDTO consultarUsuario(@PathVariable("id") Long id) {
        return usuarioService.consultarUsuario(id);
    }

    @GetMapping("/api/usuarios")
    @PreAuthorize("hasRole('ADMIN')")
    List<UsuarioDTO> listarUsuarios() {
        return usuarioService.listarUsuarios();
    }

    /**
     * {@code seguridad} arma la autenticacion con el id numerico como nombre (el {@code sub} del
     * JWT, ver {@code ConvertidorDeJwtAAutenticacion}), asi que {@link Authentication#getName()} ya es el
     * id del actuante — mismo patron que el resto de los controllers (CLAUDE.md 4.11).
     */
    private static Long idDelActuante(Authentication authentication) {
        return Long.valueOf(authentication.getName());
    }
}
