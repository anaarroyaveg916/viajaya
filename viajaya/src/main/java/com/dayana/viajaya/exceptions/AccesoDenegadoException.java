package com.dayana.viajaya.exceptions;

/** El usuario tiene sesión pero no permiso para la acción: se responde 403. */
public class AccesoDenegadoException extends RuntimeException {

    public AccesoDenegadoException(String mensaje) {
        super(mensaje);
    }
}
