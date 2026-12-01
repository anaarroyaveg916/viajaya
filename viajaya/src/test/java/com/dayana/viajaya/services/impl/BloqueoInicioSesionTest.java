package com.dayana.viajaya.services.impl;

import com.dayana.viajaya.dto.LoginRequest;
import com.dayana.viajaya.entities.Usuario;
import com.dayana.viajaya.exceptions.CuentaBloqueadaException;
import com.dayana.viajaya.repositories.IUsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

/** Bloqueo temporal del inicio de sesión tras varios intentos fallidos (protección contra fuerza bruta). */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("Bloqueo del inicio de sesión por intentos fallidos")
class BloqueoInicioSesionTest {

    private static final String CORREO = "laura@gmail.com";
    private static final String CLAVE = "ClaveSegura123";
    private static final Instant INICIO = Instant.parse("2026-12-01T12:00:00Z");

    @Mock
    private IUsuarioRepository usuarioRepository;

    private AuthServiceImpl authService;

    @BeforeEach
    void setUp() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
        authService = new AuthServiceImpl(usuarioRepository, passwordEncoder);
        authService.setReloj(Clock.fixed(INICIO, ZoneOffset.UTC));

        Usuario usuario = new Usuario();
        usuario.setId(1);
        usuario.setNombre("Laura");
        usuario.setCorreo(CORREO);
        usuario.setPasswordHash(passwordEncoder.encode(CLAVE));
        when(usuarioRepository.findByCorreoIgnoreCase(CORREO)).thenReturn(Optional.of(usuario));
        when(usuarioRepository.findByCorreoIgnoreCase("nadie@gmail.com")).thenReturn(Optional.empty());
    }

    @Test
    @DisplayName("Tras 5 intentos fallidos se rechaza incluso la contraseña correcta")
    void bloqueaTrasIntentosFallidos() {
        fallar(CORREO, AuthServiceImpl.MAX_INTENTOS_FALLIDOS);

        CuentaBloqueadaException ex = assertThrows(CuentaBloqueadaException.class, () -> login(CORREO, CLAVE));
        assertEquals(AuthServiceImpl.DURACION_BLOQUEO.toSeconds(), ex.getSegundosRestantes());
    }

    @Test
    @DisplayName("Al terminar el bloqueo se puede volver a iniciar sesión")
    void desbloqueaAlTerminarElTiempo() {
        fallar(CORREO, AuthServiceImpl.MAX_INTENTOS_FALLIDOS);

        authService.setReloj(Clock.fixed(INICIO.plus(AuthServiceImpl.DURACION_BLOQUEO), ZoneOffset.UTC));

        assertNotNull(login(CORREO, CLAVE).getToken());
    }

    @Test
    @DisplayName("Un inicio de sesión correcto reinicia el conteo de fallos")
    void inicioCorrectoReiniciaElConteo() {
        fallar(CORREO, AuthServiceImpl.MAX_INTENTOS_FALLIDOS - 1);
        login(CORREO, CLAVE);
        fallar(CORREO, AuthServiceImpl.MAX_INTENTOS_FALLIDOS - 1);

        assertNotNull(login(CORREO, CLAVE).getToken());
    }

    @Test
    @DisplayName("Los fallos fuera de la ventana de tiempo no se acumulan")
    void fallosAntiguosNoCuentan() {
        fallar(CORREO, AuthServiceImpl.MAX_INTENTOS_FALLIDOS - 1);
        authService.setReloj(Clock.fixed(
                INICIO.plus(AuthServiceImpl.VENTANA_INTENTOS).plus(Duration.ofSeconds(1)), ZoneOffset.UTC));
        fallar(CORREO, 1);

        assertNotNull(login(CORREO, CLAVE).getToken());
    }

    @Test
    @DisplayName("Un correo que no existe se bloquea igual, sin revelar si la cuenta existe")
    void correoInexistenteSeBloqueaIgual() {
        fallar("nadie@gmail.com", AuthServiceImpl.MAX_INTENTOS_FALLIDOS);

        assertThrows(CuentaBloqueadaException.class, () -> login("nadie@gmail.com", CLAVE));
    }

    @Test
    @DisplayName("Una contraseña de más de 72 bytes es un intento fallido, no un error del servidor")
    void contrasenaDemasiadoLarga() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> login(CORREO, "A1" + "x".repeat(98)));
        assertEquals("Credenciales inválidas", ex.getMessage());
    }

    private void fallar(String correo, int veces) {
        for (int i = 0; i < veces; i++) {
            assertThrows(IllegalArgumentException.class, () -> login(correo, "Incorrecta123"));
        }
    }

    private com.dayana.viajaya.dto.LoginResponse login(String correo, String clave) {
        LoginRequest request = new LoginRequest();
        request.setCorreo(correo);
        request.setPassword(clave);
        return authService.login(request);
    }
}
