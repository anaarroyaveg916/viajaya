package com.dayana.viajaya.controllers;

import com.dayana.viajaya.dto.RegistroUsuarioRequest;
import com.dayana.viajaya.dto.RegistroUsuarioResponse;
import com.dayana.viajaya.entities.Usuario;
import com.dayana.viajaya.exceptions.RegistroValidacionException;
import com.dayana.viajaya.security.ControlAcceso;
import com.dayana.viajaya.services.IUsuarioService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * El registro es público; el resto exige sesión ({@code SessionAuthFilter}). Cada usuario solo
 * ve, modifica o elimina su propia cuenta: la de otro responde 404 para no revelar que existe.
 * Listar todos los usuarios y crearlos por el CRUD solo lo hace un administrador.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/usuarios")
public class UsuarioController {

    private final IUsuarioService usuarioService;
    private final ControlAcceso controlAcceso;

    @PostMapping("/registro")
    public ResponseEntity<RegistroUsuarioResponse> registrar(@RequestBody RegistroUsuarioRequest request) {
        RegistroUsuarioResponse response = usuarioService.registrar(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public List<Usuario> findAll(@RequestAttribute(ControlAcceso.USUARIO_AUTENTICADO) Usuario sesion) {
        controlAcceso.exigirAdministrador(sesion);
        return usuarioService.findAll();
    }

    @GetMapping("/{id}")
    public ResponseEntity<Usuario> findById(
            @PathVariable Integer id,
            @RequestAttribute(ControlAcceso.USUARIO_AUTENTICADO) Usuario sesion) {
        if (!controlAcceso.puedeAcceder(sesion, id)) return ResponseEntity.notFound().build();
        Usuario usuario = usuarioService.findById(id);
        if (usuario == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok(usuario);
    }

    @PostMapping
    public ResponseEntity<Usuario> save(
            @RequestBody Usuario usuario,
            @RequestAttribute(ControlAcceso.USUARIO_AUTENTICADO) Usuario sesion) {
        controlAcceso.exigirAdministrador(sesion);
        return ResponseEntity.status(HttpStatus.CREATED).body(usuarioService.save(usuario));
    }

    @PutMapping("/{id}")
    public ResponseEntity<Usuario> update(
            @PathVariable Integer id,
            @RequestBody Usuario usuario,
            @RequestAttribute(ControlAcceso.USUARIO_AUTENTICADO) Usuario sesion) {
        if (!controlAcceso.puedeAcceder(sesion, id)) return ResponseEntity.notFound().build();
        Usuario actualizado = usuarioService.update(id, usuario);
        if (actualizado == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok(actualizado);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteById(
            @PathVariable Integer id,
            @RequestAttribute(ControlAcceso.USUARIO_AUTENTICADO) Usuario sesion) {
        if (!controlAcceso.puedeAcceder(sesion, id)) return ResponseEntity.notFound().build();
        if (usuarioService.findById(id) == null) return ResponseEntity.notFound().build();
        usuarioService.deleteById(id);
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(RegistroValidacionException.class)
    public ResponseEntity<Map<String, Object>> manejarErrorRegistro(RegistroValidacionException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of(
                "error", ex.getMessage(),
                "campos", ex.getErroresPorCampo()
        ));
    }
}
