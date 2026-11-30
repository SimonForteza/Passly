package com.passly.seguridad;

import com.passly.usuarios.Rol;
import com.passly.usuarios.UsuarioService;
import com.passly.usuarios.dto.CrearUsuarioRequest;
import com.passly.usuarios.dto.UsuarioDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.UUID;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * El camino feliz de HU-12: un ADMIN da de alta cuentas con permisos especiales y lista usuarios.
 * Las denegaciones (anonimo y no-ADMIN) ya las cubre {@code PruebasDeSeguridadTest}.
 */
@SpringBootTest
class AltaDeUsuariosPorAdminTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UsuarioService usuarioService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void unAdminDaDeAltaUnValidadorYLoVeEnElListado() throws Exception {
        RequestPostProcessor admin = comoAdmin();
        String email = emailNuevo();

        mockMvc.perform(post("/api/usuarios").with(admin)
                        .contentType(MediaType.APPLICATION_JSON).content(alta(email, "VALIDADOR")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.rol").value("VALIDADOR"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        mockMvc.perform(get("/api/usuarios").with(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].email", hasItem(email)));
    }

    @Test
    void darDeAltaUnEmailYaUsadoDa409() throws Exception {
        RequestPostProcessor admin = comoAdmin();
        String email = emailNuevo();
        mockMvc.perform(post("/api/usuarios").with(admin)
                        .contentType(MediaType.APPLICATION_JSON).content(alta(email, "ORGANIZADOR")))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/usuarios").with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(alta(email.toUpperCase(java.util.Locale.ROOT), "VALIDADOR")))
                .andExpect(status().isConflict());
    }

    private RequestPostProcessor comoAdmin() {
        UsuarioDTO admin = usuarioService.registrarUsuario(
                new CrearUsuarioRequest(emailNuevo(), "Admin de Prueba", "passly1234", Rol.ADMIN));
        return user(admin.id().toString()).roles("ADMIN");
    }

    private static String emailNuevo() {
        return "alta-" + UUID.randomUUID() + "@test.passly";
    }

    private static String alta(String email, String rol) {
        return "{\"email\":\"" + email + "\",\"nombre\":\"Persona\",\"password\":\"passly1234\",\"rol\":\"" + rol + "\"}";
    }
}
