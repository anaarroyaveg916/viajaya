package com.dayana.viajaya.services.impl;

import com.dayana.viajaya.dto.LoginRequest;
import com.dayana.viajaya.dto.LoginResponse;
import com.dayana.viajaya.dto.LogoutResponse;
import com.dayana.viajaya.entities.Usuario;
import com.dayana.viajaya.exceptions.CuentaBloqueadaException;
import com.dayana.viajaya.repositories.IUsuarioRepository;
import com.dayana.viajaya.services.IAuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements IAuthService {

    private static final String MENSAJE_CREDENCIALES_INVALIDAS = "Credenciales inválidas";

    /** Intentos fallidos seguidos que se permiten antes de bloquear el inicio de sesión. */
    static final int MAX_INTENTOS_FALLIDOS = 5;
    /** Los fallos cuentan dentro de esta ventana; pasada, el conteo vuelve a empezar. */
    static final Duration VENTANA_INTENTOS = Duration.ofMinutes(5);
    /** Tiempo que dura el bloqueo. */
    static final Duration DURACION_BLOQUEO = Duration.ofMinutes(15);
    /** BCrypt solo admite 72 bytes; una contraseña más larga nunca puede coincidir. */
    private static final int MAX_BYTES_CONTRASENA = 72;
    /** Tamaño a partir del cual se descartan los registros de intentos ya vencidos. */
    private static final int MAX_REGISTROS_INTENTOS = 10_000;

    private final IUsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;

    // Almacén de sesiones activas en memoria (token -> usuarioId)
    private final Map<String, Integer> sesionesActivas = new ConcurrentHashMap<>();

    // Intentos fallidos por correo. Se registran aunque el correo no exista, para que el
    // bloqueo no revele qué cuentas están registradas.
    private final Map<String, Intentos> intentosPorCorreo = new ConcurrentHashMap<>();

    private Clock reloj = Clock.systemUTC();

    private record Intentos(int fallidos, Instant primero, Instant bloqueadoHasta) {
    }

    @Override
    public LoginResponse login(LoginRequest request) {
        if (request == null
                || request.getCorreo() == null || request.getCorreo().isBlank()
                || request.getPassword() == null || request.getPassword().isBlank()) {
            throw new IllegalArgumentException(MENSAJE_CREDENCIALES_INVALIDAS);
        }

        String correoNormalizado = request.getCorreo().trim().toLowerCase();
        verificarBloqueo(correoNormalizado);

        Usuario usuario = usuarioRepository.findByCorreoIgnoreCase(correoNormalizado).orElse(null);

        if (!credencialesValidas(usuario, request.getPassword())) {
            registrarFallo(correoNormalizado);
            throw new IllegalArgumentException(MENSAJE_CREDENCIALES_INVALIDAS);
        }

        intentosPorCorreo.remove(correoNormalizado);

        String token = UUID.randomUUID().toString();
        sesionesActivas.put(token, usuario.getId());

        return new LoginResponse(
                token,
                usuario.getId(),
                usuario.getNombre(),
                usuario.getApellido(),
                usuario.getCorreo(),
                "Inicio de sesión exitoso"
        );
    }

    @Override
    public LogoutResponse logout(String token) {
        String tokenLimpio = normalizarToken(token);
        if (tokenLimpio == null || !sesionesActivas.containsKey(tokenLimpio)) {
            throw new IllegalArgumentException("No existe una sesión activa para cerrar");
        }

        sesionesActivas.remove(tokenLimpio);
        return new LogoutResponse(true, "Sesión cerrada correctamente");
    }

    @Override
    public Optional<Usuario> validarSesionActiva(String token) {
        String tokenLimpio = normalizarToken(token);
        if (tokenLimpio == null) {
            return Optional.empty();
        }

        Integer usuarioId = sesionesActivas.get(tokenLimpio);
        if (usuarioId == null) {
            return Optional.empty();
        }

        return usuarioRepository.findById(usuarioId);
    }

    /** Solo para pruebas: permite simular el paso del tiempo. */
    void setReloj(Clock reloj) {
        this.reloj = reloj;
    }

    private boolean credencialesValidas(Usuario usuario, String password) {
        return usuario != null
                && usuario.getPasswordHash() != null && !usuario.getPasswordHash().isBlank()
                && password.getBytes(StandardCharsets.UTF_8).length <= MAX_BYTES_CONTRASENA
                && passwordEncoder.matches(password, usuario.getPasswordHash());
    }

    private void verificarBloqueo(String correo) {
        Intentos intentos = intentosPorCorreo.get(correo);
        if (intentos == null || intentos.bloqueadoHasta() == null) {
            return;
        }
        Instant ahora = reloj.instant();
        if (ahora.isBefore(intentos.bloqueadoHasta())) {
            long segundos = Math.max(1, Duration.between(ahora, intentos.bloqueadoHasta()).toSeconds());
            throw new CuentaBloqueadaException(segundos);
        }
        // El bloqueo ya terminó: se empieza de cero.
        intentosPorCorreo.remove(correo, intentos);
    }

    private void registrarFallo(String correo) {
        Instant ahora = reloj.instant();
        intentosPorCorreo.compute(correo, (clave, previo) -> {
            Intentos vigentes = previo == null || ventanaVencida(previo, ahora)
                    ? new Intentos(0, ahora, null)
                    : previo;
            int fallidos = vigentes.fallidos() + 1;
            Instant bloqueadoHasta = fallidos >= MAX_INTENTOS_FALLIDOS ? ahora.plus(DURACION_BLOQUEO) : null;
            return new Intentos(fallidos, vigentes.primero(), bloqueadoHasta);
        });
        if (intentosPorCorreo.size() > MAX_REGISTROS_INTENTOS) {
            intentosPorCorreo.values().removeIf(intentos -> intentos.bloqueadoHasta() == null
                    ? ventanaVencida(intentos, ahora)
                    : !ahora.isBefore(intentos.bloqueadoHasta()));
        }
    }

    private boolean ventanaVencida(Intentos intentos, Instant ahora) {
        return Duration.between(intentos.primero(), ahora).compareTo(VENTANA_INTENTOS) > 0;
    }

    private String normalizarToken(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        String valor = token.trim();
        if (valor.toLowerCase().startsWith("bearer ")) {
            valor = valor.substring(7).trim();
        }
        return valor.isEmpty() ? null : valor;
    }
}
