package com.dayana.viajaya.services.impl;

import com.dayana.viajaya.dto.RegistroUsuarioRequest;
import com.dayana.viajaya.dto.RegistroUsuarioResponse;
import com.dayana.viajaya.entities.Rol;
import com.dayana.viajaya.entities.Usuario;
import com.dayana.viajaya.exceptions.RegistroValidacionException;
import com.dayana.viajaya.repositories.IUsuarioRepository;
import com.dayana.viajaya.services.IUsuarioService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class UsuarioServiceImpl implements IUsuarioService {

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final Pattern PASSWORD_PATTERN =
            Pattern.compile("^(?=.*[A-Za-z])(?=.*\\d)\\S{8,}$");

    // Longitudes máximas: las de las columnas de la tabla usuarios.
    private static final int MAX_NOMBRE = 100;
    private static final int MAX_APELLIDO = 100;
    private static final int MAX_CORREO = 150;
    private static final int MAX_TELEFONO = 20;
    // BCrypt solo admite 72 bytes; una contraseña más larga no se puede cifrar.
    private static final int MAX_BYTES_PASSWORD = 72;
    private static final String MENSAJE_PASSWORD_LARGA = "La contraseña no puede tener más de 72 caracteres";

    private final IUsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public List<Usuario> findAll() {
        return usuarioRepository.findAll();
    }

    @Override
    public Usuario findById(Integer id) {
        return usuarioRepository.findById(id).orElse(null);
    }

    @Override
    public Usuario save(Usuario usuario) {
        if (usuario.getPasswordHash() != null && !usuario.getPasswordHash().isBlank()) {
            validarLongitudPassword(usuario.getPasswordHash());
            usuario.setPasswordHash(passwordEncoder.encode(usuario.getPasswordHash()));
        }
        if (usuario.getRol() == null) {
            usuario.setRol(Rol.CLIENTE);
        }
        return usuarioRepository.save(usuario);
    }

    @Override
    public Usuario update(Integer id, Usuario usuario) {
        Usuario usuarioDb = findById(id);
        if (usuarioDb == null) return null;

        usuarioDb.setNombre(usuario.getNombre());
        usuarioDb.setApellido(usuario.getApellido());
        usuarioDb.setCorreo(usuario.getCorreo());
        usuarioDb.setTelefono(usuario.getTelefono());

        if (usuario.getPasswordHash() != null && !usuario.getPasswordHash().isBlank()) {
            validarLongitudPassword(usuario.getPasswordHash());
            usuarioDb.setPasswordHash(passwordEncoder.encode(usuario.getPasswordHash()));
        }

        return usuarioRepository.save(usuarioDb);
    }

    private void validarLongitudPassword(String password) {
        if (excedeBytesPassword(password)) {
            throw new RegistroValidacionException(Map.of("password", MENSAJE_PASSWORD_LARGA));
        }
    }

    private static boolean excedeBytesPassword(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES_PASSWORD;
    }

    @Override
    public void deleteById(Integer id) {
        usuarioRepository.deleteById(id);
    }

    @Override
    public RegistroUsuarioResponse registrar(RegistroUsuarioRequest request) {
        Map<String, String> errores = new LinkedHashMap<>();

        if (request == null) {
            errores.put("nombre", "El nombre es obligatorio");
            errores.put("correo", "El correo electrónico es obligatorio");
            errores.put("password", "La contraseña es obligatoria");
            throw new RegistroValidacionException(errores);
        }

        String nombre = request.getNombre() != null ? request.getNombre().trim() : "";
        String apellido = request.getApellido() != null ? request.getApellido().trim() : "";
        String correo = request.getCorreo() != null ? request.getCorreo().trim().toLowerCase() : "";
        String telefono = request.getTelefono() != null ? request.getTelefono().trim() : null;
        String password = request.getPassword();

        if (nombre.isEmpty()) {
            errores.put("nombre", "El nombre es obligatorio");
        } else if (nombre.length() > MAX_NOMBRE) {
            errores.put("nombre", "El nombre no puede tener más de " + MAX_NOMBRE + " caracteres");
        }

        if (apellido.length() > MAX_APELLIDO) {
            errores.put("apellido", "El apellido no puede tener más de " + MAX_APELLIDO + " caracteres");
        }

        if (correo.isEmpty()) {
            errores.put("correo", "El correo electrónico es obligatorio");
        } else if (correo.length() > MAX_CORREO) {
            errores.put("correo", "El correo electrónico no puede tener más de " + MAX_CORREO + " caracteres");
        } else if (!EMAIL_PATTERN.matcher(correo).matches()) {
            errores.put("correo", "El formato del correo electrónico no es válido");
        } else if (usuarioRepository.existsByCorreoIgnoreCase(correo)) {
            errores.put("correo", "El correo electrónico ya está registrado");
        }

        if (telefono != null && telefono.length() > MAX_TELEFONO) {
            errores.put("telefono", "El teléfono no puede tener más de " + MAX_TELEFONO + " caracteres");
        }

        if (password == null || password.isBlank()) {
            errores.put("password", "La contraseña es obligatoria");
        } else if (excedeBytesPassword(password)) {
            errores.put("password", MENSAJE_PASSWORD_LARGA);
        } else if (!PASSWORD_PATTERN.matcher(password).matches()) {
            errores.put("password", "La contraseña debe tener al menos 8 caracteres, una letra y un número");
        }

        if (!errores.isEmpty()) {
            throw new RegistroValidacionException(errores);
        }

        Usuario nuevoUsuario = new Usuario();
        nuevoUsuario.setNombre(nombre);
        nuevoUsuario.setApellido(apellido);
        nuevoUsuario.setCorreo(correo);
        nuevoUsuario.setTelefono(telefono);
        nuevoUsuario.setPasswordHash(passwordEncoder.encode(password));
        // Quien se registra siempre es cliente; el rol de administrador se asigna en la base.
        nuevoUsuario.setRol(Rol.CLIENTE);

        Usuario guardado = usuarioRepository.save(nuevoUsuario);

        return new RegistroUsuarioResponse(
                guardado.getId(),
                guardado.getNombre(),
                guardado.getApellido(),
                guardado.getCorreo(),
                guardado.getTelefono(),
                "Cuenta creada exitosamente"
        );
    }
}