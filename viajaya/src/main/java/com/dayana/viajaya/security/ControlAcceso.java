package com.dayana.viajaya.security;

import com.dayana.viajaya.entities.Rol;
import com.dayana.viajaya.entities.Usuario;
import com.dayana.viajaya.exceptions.AccesoDenegadoException;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * Reglas de autorización de la API.
 * <ul>
 *   <li>Cada usuario solo accede a sus propios datos (perfil y reservas).</li>
 *   <li>Las operaciones administrativas (listados completos, CRUD de reservas y catálogo de
 *       vuelos) solo las hace un usuario con rol {@link Rol#ADMINISTRADOR}.</li>
 * </ul>
 * El rol se lee del usuario de la sesión, que {@link SessionAuthFilter} carga de la base en cada
 * petición: un cambio de rol aplica de inmediato.
 */
@Component
public class ControlAcceso {

    /** Atributo de la petición donde {@link SessionAuthFilter} deja el usuario de la sesión. */
    public static final String USUARIO_AUTENTICADO = "usuarioAutenticado";

    public boolean esAdministrador(Usuario usuario) {
        return usuario != null && usuario.getRol() == Rol.ADMINISTRADOR;
    }

    /** El usuario de la sesión es el dueño del recurso o un administrador. */
    public boolean puedeAcceder(Usuario usuario, Integer duenoId) {
        return usuario != null && (esAdministrador(usuario) || Objects.equals(usuario.getId(), duenoId));
    }

    /** Responde 403 si el usuario de la sesión no es administrador. */
    public void exigirAdministrador(Usuario usuario) {
        if (!esAdministrador(usuario)) {
            throw new AccesoDenegadoException("Solo un administrador puede realizar esta acción");
        }
    }
}
