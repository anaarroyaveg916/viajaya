package com.dayana.viajaya.controllers;

import com.dayana.viajaya.entities.Usuario;
import com.dayana.viajaya.entities.Vuelo;
import com.dayana.viajaya.security.ControlAcceso;
import com.dayana.viajaya.services.IVueloService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Consultar el catálogo es público. Crear, modificar o eliminar vuelos exige sesión
 * ({@code SessionAuthFilter}) y que el usuario sea administrador.
 */
@RestController
@RequestMapping("/vuelos")
public class VueloController {
    private final IVueloService vueloService;
    private final ControlAcceso controlAcceso;

    public VueloController(IVueloService vueloService, ControlAcceso controlAcceso) {
        this.vueloService = vueloService;
        this.controlAcceso = controlAcceso;
    }

    @GetMapping
    public List<Vuelo> findAll() {
        return vueloService.findAll();
    }

    /**
     * Extensión PVY-9: búsqueda con validaciones de negocio.
     * La guía base Usuario/Reserva no incluía este endpoint.
     */
    @GetMapping("/buscar")
    public ResponseEntity<?> buscar(
            @RequestParam(required = false) String origen,
            @RequestParam(required = false) String destino,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaSalida,
            @RequestParam(required = false) Integer pasajeros) {
        List<Vuelo> resultados = vueloService.buscar(origen, destino, fechaSalida, pasajeros);
        if (resultados.isEmpty()) {
            Map<String, String> respuesta = new HashMap<>();
            respuesta.put("mensaje", "No hay resultados para los criterios indicados. Modifique origen, destino, fecha o pasajeros.");
            return ResponseEntity.ok(respuesta);
        }
        return ResponseEntity.ok(resultados);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Vuelo> findById(@PathVariable Integer id) {
        Vuelo vuelo = vueloService.findById(id);
        if (vuelo == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok(vuelo);
    }

    @PostMapping
    public ResponseEntity<Vuelo> save(
            @RequestBody Vuelo vuelo,
            @RequestAttribute(ControlAcceso.USUARIO_AUTENTICADO) Usuario usuario) {
        controlAcceso.exigirAdministrador(usuario);
        return ResponseEntity.status(HttpStatus.CREATED).body(vueloService.save(vuelo));
    }

    @PutMapping("/{id}")
    public ResponseEntity<Vuelo> update(
            @PathVariable Integer id, @RequestBody Vuelo vuelo,
            @RequestAttribute(ControlAcceso.USUARIO_AUTENTICADO) Usuario usuario) {
        controlAcceso.exigirAdministrador(usuario);
        Vuelo actualizado = vueloService.update(id, vuelo);
        if (actualizado == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok(actualizado);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteById(
            @PathVariable Integer id,
            @RequestAttribute(ControlAcceso.USUARIO_AUTENTICADO) Usuario usuario) {
        controlAcceso.exigirAdministrador(usuario);
        if (vueloService.findById(id) == null) return ResponseEntity.notFound().build();
        vueloService.deleteById(id);
        return ResponseEntity.noContent().build();
    }
}
