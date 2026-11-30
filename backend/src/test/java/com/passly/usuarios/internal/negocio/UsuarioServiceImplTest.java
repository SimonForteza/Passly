package com.passly.usuarios.internal.negocio;

import com.passly.usuarios.EmailYaRegistradoException;
import com.passly.usuarios.Rol;
import com.passly.usuarios.UsuarioNoEncontradoException;
import com.passly.usuarios.autenticacion.CredencialDTO;
import com.passly.usuarios.dto.CrearUsuarioRequest;
import com.passly.usuarios.dto.UsuarioDTO;
import com.passly.usuarios.internal.datos.Usuario;
import com.passly.usuarios.internal.datos.UsuarioRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Reglas de {@link UsuarioServiceImpl} sin Spring ni base (PAS-49): alta con email normalizado y
 * clave hasheada, email repetido, consultas y capacidades. Usa el BCrypt real, el mismo que el
 * {@code @Bean} del componente, para probar que la clave nunca se guarda en texto plano.
 */
class UsuarioServiceImplTest {

    private final UsuarioRepository repositorio = mock(UsuarioRepository.class);
    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final ApplicationEventPublisher eventos = mock(ApplicationEventPublisher.class);
    private final UsuarioServiceImpl servicio = new UsuarioServiceImpl(repositorio, new UsuarioMapper(), encoder, eventos);

    @Test
    void registrarGuardaElEmailNormalizadoYLaClaveHasheada() {
        when(repositorio.existsByEmailIgnoreCase("Ana@Passly.test")).thenReturn(false);
        when(repositorio.save(any(Usuario.class))).thenAnswer(inv -> conId(inv.getArgument(0), 5L));

        UsuarioDTO dto = servicio.registrarUsuario(
                new CrearUsuarioRequest("  Ana@Passly.test ", "Ana", "clave-segura-123", Rol.COMPRADOR));

        ArgumentCaptor<Usuario> guardado = ArgumentCaptor.forClass(Usuario.class);
        verify(repositorio).save(guardado.capture());
        assertThat(guardado.getValue().getEmail()).isEqualTo("ana@passly.test");
        assertThat(guardado.getValue().getPasswordHash()).isNotEqualTo("clave-segura-123");
        assertThat(encoder.matches("clave-segura-123", guardado.getValue().getPasswordHash())).isTrue();
        assertThat(dto).isEqualTo(new UsuarioDTO(5L, "ana@passly.test", "Ana", Rol.COMPRADOR));
    }

    @Test
    void registroPublicoEmiteEventoAlEmailNormalizadoYGuardaSoloHash() throws Exception {
        when(repositorio.save(any(Usuario.class))).thenAnswer(inv -> conId(inv.getArgument(0), 5L));
        servicio.registrarCompradorPublico(new CrearUsuarioRequest("  Ana@Passly.test ", "Ana", "clave-segura-123", Rol.COMPRADOR));
        var evento = ArgumentCaptor.forClass(Object.class);
        verify(eventos).publishEvent(evento.capture());
        var aviso = (com.passly.usuarios.VerificacionSolicitada) evento.getValue();
        assertThat(aviso.email()).isEqualTo("ana@passly.test");
        var guardado = ArgumentCaptor.forClass(Usuario.class);
        verify(repositorio).save(guardado.capture());
        String esperado = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(aviso.token().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        assertThat(ReflectionTestUtils.getField(guardado.getValue(), "verificacionHash")).isEqualTo(esperado);
        assertThat(ReflectionTestUtils.getField(guardado.getValue(), "verificacionVence")).isNotNull();
    }

    @Test
    void tokenMalformadoNoConsultaRepositorio() {
        assertThat(servicio.confirmarEmail("invalido")).isFalse();
        verify(repositorio, never()).consumirVerificacion(any(), any());
    }

    @Test
    void registrarUnEmailYaUsadoLanzaConflictoYNoGuarda() {
        when(repositorio.existsByEmailIgnoreCase("ana@passly.test")).thenReturn(true);

        assertThatThrownBy(() -> servicio.registrarUsuario(
                new CrearUsuarioRequest("ana@passly.test", "Ana", "clave-segura-123", Rol.COMPRADOR)))
                .isInstanceOf(EmailYaRegistradoException.class);
        verify(repositorio, never()).save(any());
    }

    @Test
    void consultarPorIdYPorEmailDevuelveElUsuario() {
        Usuario ana = usuario(5L, Rol.COMPRADOR);
        when(repositorio.findById(5L)).thenReturn(Optional.of(ana));
        when(repositorio.findByEmailIgnoreCase("ana@passly.test")).thenReturn(Optional.of(ana));

        assertThat(servicio.consultarUsuario(5L).email()).isEqualTo("ana@passly.test");
        assertThat(servicio.consultarUsuarioPorEmail(" ana@passly.test ").id()).isEqualTo(5L);
    }

    @Test
    void consultarUnUsuarioInexistenteLanza404() {
        when(repositorio.findById(9L)).thenReturn(Optional.empty());
        when(repositorio.findByEmailIgnoreCase("nadie@passly.test")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.consultarUsuario(9L)).isInstanceOf(UsuarioNoEncontradoException.class);
        assertThatThrownBy(() -> servicio.consultarUsuarioPorEmail("nadie@passly.test"))
                .isInstanceOf(UsuarioNoEncontradoException.class);
    }

    @Test
    void listarDevuelveTodosEnElOrdenDelRepositorio() {
        when(repositorio.findAllByOrderByEmailAsc()).thenReturn(List.of(usuario(1L, Rol.ADMIN), usuario(2L, Rol.COMPRADOR)));

        assertThat(servicio.listarUsuarios()).extracting(UsuarioDTO::id).containsExactly(1L, 2L);
    }

    @Test
    void laCredencialLlevaElHashYElRolParaQueSeguridadVerifiqueElLogin() {
        Usuario ana = usuario(5L, Rol.VALIDADOR);
        when(repositorio.findByEmailIgnoreCase("ana@passly.test")).thenReturn(Optional.of(ana));
        when(repositorio.findByEmailIgnoreCase("nadie@passly.test")).thenReturn(Optional.empty());

        Optional<CredencialDTO> credencial = servicio.buscarCredencialPorEmail(" ana@passly.test ");

        assertThat(credencial).contains(new CredencialDTO(5L, "ana@passly.test", ana.getPasswordHash(), Rol.VALIDADOR));
        assertThat(servicio.buscarCredencialPorEmail("nadie@passly.test")).isEmpty();
    }

    @Test
    void habilitarUnaCapacidadActualizaElRolDelUsuario() {
        Usuario ana = usuario(5L, Rol.COMPRADOR);
        when(repositorio.bloquearPorId(5L)).thenReturn(Optional.of(ana));

        assertThat(servicio.habilitarCapacidad(5L, Rol.ORGANIZADOR).rol()).isEqualTo(Rol.ORGANIZADOR);
        assertThat(ana.getRol()).isEqualTo(Rol.ORGANIZADOR);
    }

    @Test
    void habilitarCapacidadDeUnUsuarioInexistenteLanza404() {
        when(repositorio.bloquearPorId(9L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> servicio.habilitarCapacidad(9L, Rol.VALIDADOR))
                .isInstanceOf(UsuarioNoEncontradoException.class);
    }

    private Usuario usuario(long id, Rol rol) {
        return conId(new Usuario("ana@passly.test", "Ana", encoder.encode("clave-segura-123"), rol), id);
    }

    private static Usuario conId(Usuario usuario, long id) {
        ReflectionTestUtils.setField(usuario, "id", id);
        return usuario;
    }
}
