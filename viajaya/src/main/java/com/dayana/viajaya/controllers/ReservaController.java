
package com.dayana.viajaya.controllers;

import com.dayana.viajaya.dto.ConfirmacionReservaDTO;
import com.dayana.viajaya.dto.IniciarReservaRequest;
import com.dayana.viajaya.dto.IniciarReservaResponse;
import com.dayana.viajaya.entities.Reserva;
import com.dayana.viajaya.entities.Usuario;
import com.dayana.viajaya.exceptions.AccesoDenegadoException;
import com.dayana.viajaya.security.ControlAcceso;
import com.dayana.viajaya.services.IComprobanteService;
import com.dayana.viajaya.services.IReservaService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Todas las rutas exigen sesión ({@code SessionAuthFilter}). Cada usuario solo ve y usa sus
 * propias reservas: una reserva ajena responde 404, igual que una inexistente, para no revelar
 * que existe. Listar todas las reservas y el CRUD (crear, modificar y eliminar sin pasar por
 * /iniciar) solo lo hace un administrador.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/reservas")
public class ReservaController {

    private final IReservaService reservaService;
    private final IComprobanteService comprobanteService;
    private final ControlAcceso controlAcceso;

    // Consultar todas las reservas (administrador)
    @GetMapping
    public List<Reserva> findAll(@RequestAttribute(ControlAcceso.USUARIO_AUTENTICADO) Usuario usuario) {
        controlAcceso.exigirAdministrador(usuario);
        return reservaService.findAll();
    }

    // Consultar una reserva por identificador (propia)
    @GetMapping("/{id}")
    public ResponseEntity<Reserva> findById(
            @PathVariable Integer id,
            @RequestAttribute(ControlAcceso.USUARIO_AUTENTICADO) Usuario usuario) {

        Reserva reserva = reservaService.findById(id);

        if (reserva == null || !controlAcceso.puedeAcceder(usuario, reserva.getUsuarioId())) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(reserva);
    }

    // Consultar las reservas de un usuario (las propias)
    @GetMapping("/usuario/{usuarioId}")
    public ResponseEntity<List<Reserva>> findByUsuarioId(
            @PathVariable Integer usuarioId,
            @RequestAttribute(ControlAcceso.USUARIO_AUTENTICADO) Usuario usuario) {

        if (!controlAcceso.puedeAcceder(usuario, usuarioId)) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(reservaService.findByUsuarioId(usuarioId));
    }

    // Consultar la confirmación de una reserva del usuario
    @GetMapping("/{id}/confirmacion")
    public ResponseEntity<ConfirmacionReservaDTO> obtenerConfirmacion(
            @PathVariable Integer id,
            @RequestParam Integer usuarioId,
            @RequestAttribute(ControlAcceso.USUARIO_AUTENTICADO) Usuario usuario) {

        // El usuarioId debe ser el de la sesión: si es de otra persona se responde igual que con
        // una reserva ajena, sin revelar datos.
        if (!controlAcceso.puedeAcceder(usuario, usuarioId)) {
            return ResponseEntity.notFound().build();
        }

        ConfirmacionReservaDTO confirmacion =
                comprobanteService.obtenerConfirmacion(id, usuarioId);

        if (confirmacion == null) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(confirmacion);
    }

    // Descargar el comprobante de una reserva en PDF
    @GetMapping("/{id}/comprobante")
    public ResponseEntity<byte[]> generarComprobante(
            @PathVariable Integer id,
            @RequestParam Integer usuarioId,
            @RequestAttribute(ControlAcceso.USUARIO_AUTENTICADO) Usuario usuario) {

        if (!controlAcceso.puedeAcceder(usuario, usuarioId)) {
            return ResponseEntity.notFound().build();
        }

        byte[] comprobante =
                comprobanteService.generarComprobantePdf(id, usuarioId);

        if (comprobante == null) {
            return ResponseEntity.notFound().build();
        }

        ContentDisposition adjunto = ContentDisposition.attachment()
                .filename("comprobante-reserva-" + id + ".pdf")
                .build();

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, adjunto.toString())
                .body(comprobante);
    }

    // Enviar el comprobante de una reserva al correo del titular
    @PostMapping("/{id}/comprobante/correo")
    public ResponseEntity<Map<String, String>> enviarComprobantePorCorreo(
            @PathVariable Integer id,
            @RequestParam Integer usuarioId,
            @RequestAttribute(ControlAcceso.USUARIO_AUTENTICADO) Usuario usuario) {

        if (!controlAcceso.puedeAcceder(usuario, usuarioId)) {
            return ResponseEntity.notFound().build();
        }

        String correo =
                comprobanteService.enviarComprobantePorCorreo(id, usuarioId);

        if (correo == null) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(
                Map.of("mensaje", "El comprobante fue enviado al correo " + correo)
        );
    }

    // Crear una reserva mediante el CRUD existente (administrador)
    @PostMapping
    public ResponseEntity<Reserva> save(
            @RequestBody Reserva reserva,
            @RequestAttribute(ControlAcceso.USUARIO_AUTENTICADO) Usuario usuario) {
        controlAcceso.exigirAdministrador(usuario);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(reservaService.save(reserva));
    }

    // Iniciar una reserva con bloqueo temporal de cupos
    @PostMapping("/iniciar")
    public ResponseEntity<IniciarReservaResponse> iniciarReserva(
            @RequestBody IniciarReservaRequest request,
            @RequestAttribute(ControlAcceso.USUARIO_AUTENTICADO) Usuario usuario) {

        // La reserva se asocia al usuario autenticado. Si el cuerpo trae el usuarioId de otra
        // persona se rechaza; si no lo trae, se usa el de la sesión.
        if (request.getUsuarioId() == null) {
            request.setUsuarioId(usuario.getId());
        } else if (!controlAcceso.puedeAcceder(usuario, request.getUsuarioId())) {
            throw new AccesoDenegadoException("No puede iniciar una reserva a nombre de otro usuario");
        }

        IniciarReservaResponse respuesta =
                reservaService.iniciarReserva(request);

        return ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }

    // Actualizar una reserva (administrador)
    @PutMapping("/{id}")
    public ResponseEntity<Reserva> update(
            @PathVariable Integer id,
            @RequestBody Reserva reserva,
            @RequestAttribute(ControlAcceso.USUARIO_AUTENTICADO) Usuario usuario) {

        controlAcceso.exigirAdministrador(usuario);
        Reserva actualizada = reservaService.update(id, reserva);

        if (actualizada == null) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(actualizada);
    }

    // Actualización parcial de una reserva (administrador)
    @PatchMapping("/{id}")
    public ResponseEntity<Reserva> patch(
            @PathVariable Integer id,
            @RequestBody Reserva reserva,
            @RequestAttribute(ControlAcceso.USUARIO_AUTENTICADO) Usuario usuario) {

        controlAcceso.exigirAdministrador(usuario);
        Reserva actualizada = reservaService.patch(id, reserva);

        if (actualizada == null) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(actualizada);
    }

    // Eliminar una reserva (administrador)
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteById(
            @PathVariable Integer id,
            @RequestAttribute(ControlAcceso.USUARIO_AUTENTICADO) Usuario usuario) {

        controlAcceso.exigirAdministrador(usuario);

        if (reservaService.findById(id) == null) {
            return ResponseEntity.notFound().build();
        }

        reservaService.deleteById(id);

        return ResponseEntity.noContent().build();
    }

    // Manejar errores de validación del proceso de reserva
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> manejarErrorValidacion(
            IllegalArgumentException exception) {

        return ResponseEntity.badRequest().body(
                Map.of("error", exception.getMessage())
        );
    }
}
