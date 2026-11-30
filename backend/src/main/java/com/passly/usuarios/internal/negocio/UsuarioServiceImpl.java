package com.passly.usuarios.internal.negocio;

import com.passly.usuarios.EmailYaRegistradoException;
import com.passly.usuarios.Rol;
import com.passly.usuarios.UsuarioNoEncontradoException;
import com.passly.usuarios.UsuarioService;
import com.passly.usuarios.VerificacionSolicitada;
import com.passly.usuarios.autenticacion.CredencialDTO;
import com.passly.usuarios.dto.CrearUsuarioRequest;
import com.passly.usuarios.dto.UsuarioDTO;
import com.passly.usuarios.internal.datos.Usuario;
import com.passly.usuarios.internal.datos.UsuarioRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Implementacion de {@link UsuarioService}: las reglas del dominio y el limite transaccional.
 *
 * <p><b>Package-private a proposito.</b> Spring la instancia igual por reflexion; los demas
 * componentes solo pueden inyectar {@link UsuarioService}, sin poder nombrar esta clase concreta
 * (CLAUDE.md 4.3, regla 1).
 */
@Service
@Transactional
class UsuarioServiceImpl implements UsuarioService {
    private static final SecureRandom ALEATORIO = new SecureRandom();

    private final UsuarioRepository usuarioRepository;
    private final UsuarioMapper mapper;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher eventos;

    UsuarioServiceImpl(
            UsuarioRepository usuarioRepository,
            UsuarioMapper mapper,
            PasswordEncoder passwordEncoder,
            ApplicationEventPublisher eventos
    ) {
        this.usuarioRepository = usuarioRepository;
        this.mapper = mapper;
        this.passwordEncoder = passwordEncoder;
        this.eventos = eventos;
    }

    @Override
    public UsuarioDTO habilitarCapacidad(Long idUsuario, Rol capacidad) {
        Usuario usuario = usuarioRepository.bloquearPorId(idUsuario)
                .orElseThrow(() -> new UsuarioNoEncontradoException(idUsuario));
        usuario.habilitarCapacidad(capacidad);
        return mapper.aDTO(usuario);
    }

    @Override
    public UsuarioDTO registrarUsuario(CrearUsuarioRequest solicitud) {
        return registrar(solicitud, false);
    }

    @Override
    public UsuarioDTO registrarCompradorPublico(CrearUsuarioRequest solicitud) {
        return registrar(solicitud, solicitud.rol() == Rol.COMPRADOR);
    }

    private UsuarioDTO registrar(CrearUsuarioRequest solicitud, boolean verificar) {
        if (usuarioRepository.existsByEmailIgnoreCase(solicitud.email().trim())) {
            throw new EmailYaRegistradoException(solicitud.email());
        }

        // El texto plano se hashea aca y nunca se guarda ni se loguea: a la entidad y a la base
        // solo llega el hash BCrypt.
        String passwordHash = passwordEncoder.encode(solicitud.password());

        Usuario usuario = new Usuario(
                solicitud.email().trim().toLowerCase(Locale.ROOT),
                solicitud.nombre(),
                passwordHash,
                solicitud.rol()
        );

        if (verificar) {
            byte[] bytes = new byte[32];
            ALEATORIO.nextBytes(bytes);
            String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
            usuario.iniciarVerificacion(hash(token), Instant.now().plus(Duration.ofHours(24)));
            Usuario guardado = usuarioRepository.save(usuario);
            eventos.publishEvent(new VerificacionSolicitada(guardado.getEmail(), token));
            return mapper.aDTO(guardado);
        }
        return mapper.aDTO(usuarioRepository.save(usuario));
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public boolean confirmarEmail(String token) {
        if (token == null || !token.matches("[A-Za-z0-9_-]{43}")) {
            return false;
        }
        return usuarioRepository.consumirVerificacion(hash(token), Instant.now()) == 1;
    }

    @Override
    @Transactional(readOnly = true)
    public UsuarioDTO consultarUsuario(Long idUsuario) {
        Usuario usuario = usuarioRepository.findById(idUsuario)
                .orElseThrow(() -> new UsuarioNoEncontradoException(idUsuario));
        return mapper.aDTO(usuario);
    }

    @Override
    @Transactional(readOnly = true)
    public UsuarioDTO consultarUsuarioPorEmail(String email) {
        Usuario usuario = usuarioRepository.findByEmailIgnoreCase(email.trim())
                .orElseThrow(() -> new UsuarioNoEncontradoException(email));
        return mapper.aDTO(usuario);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UsuarioDTO> listarUsuarios() {
        return usuarioRepository.findAllByOrderByEmailAsc().stream()
                .map(mapper::aDTO)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CredencialDTO> buscarCredencialPorEmail(String email) {
        // Unico lugar donde el hash sale del componente: se arma el CredencialDTO a mano y no con
        // UsuarioMapper (que a proposito nunca lee el hash). El texto plano no interviene aca.
        return usuarioRepository.findByEmailIgnoreCase(email.trim())
                .map(u -> new CredencialDTO(u.getId(), u.getEmail(), u.getPasswordHash(), u.getRol()));
    }
}
