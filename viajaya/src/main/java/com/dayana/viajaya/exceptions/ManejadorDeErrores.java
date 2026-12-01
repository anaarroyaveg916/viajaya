package com.dayana.viajaya.exceptions;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

/**
 * Respuestas de error comunes a toda la API: siempre {"error": "..."} con un mensaje claro y sin
 * detalles internos (clases, excepciones ni SQL). Los manejadores propios de cada controlador
 * tienen prioridad sobre estos.
 */
@RestControllerAdvice
public class ManejadorDeErrores {

    /** Errores de negocio con su código, por ejemplo las validaciones de la búsqueda de vuelos. */
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> errorConEstado(ResponseStatusException ex) {
        String mensaje = ex.getReason() != null ? ex.getReason() : "No fue posible procesar la solicitud";
        return ResponseEntity.status(ex.getStatusCode()).body(Map.of("error", mensaje));
    }

    /** Un parámetro con tipo incorrecto, por ejemplo pasajeros=dos o una fecha inválida. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, String>> parametroInvalido(MethodArgumentTypeMismatchException ex) {
        return ResponseEntity.badRequest().body(Map.of(
                "error", "El valor del campo " + ex.getName() + " no es válido",
                "campo", ex.getName()));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<Map<String, String>> parametroFaltante(MissingServletRequestParameterException ex) {
        return ResponseEntity.badRequest().body(Map.of(
                "error", "Falta el campo " + ex.getParameterName(),
                "campo", ex.getParameterName()));
    }

    /** Cuerpo vacío, JSON mal formado o un dato con formato incorrecto (por ejemplo una fecha). */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> cuerpoInvalido(HttpMessageNotReadableException ex) {
        return ResponseEntity.badRequest().body(Map.of(
                "error", "La solicitud no es válida: revise que el JSON esté completo y que los datos tengan el formato correcto"));
    }

    @ExceptionHandler(AccesoDenegadoException.class)
    public ResponseEntity<Map<String, String>> accesoDenegado(AccesoDenegadoException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", ex.getMessage()));
    }

    /** Restricciones de la base, por ejemplo eliminar un usuario que tiene reservas. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, String>> conflictoDeDatos(DataIntegrityViolationException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                "error", "La operación no es posible porque entra en conflicto con otros datos registrados"));
    }
}
