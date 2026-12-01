package com.dayana.viajaya.exceptions;

import lombok.Getter;

/** Demasiados intentos de inicio de sesión fallidos: se responde 429 hasta que pase el bloqueo. */
@Getter
public class CuentaBloqueadaException extends RuntimeException {

    private final long segundosRestantes;

    public CuentaBloqueadaException(long segundosRestantes) {
        super("Demasiados intentos fallidos. Espere unos minutos e intente de nuevo.");
        this.segundosRestantes = segundosRestantes;
    }
}
