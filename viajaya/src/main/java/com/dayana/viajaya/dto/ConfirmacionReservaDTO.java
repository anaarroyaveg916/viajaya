package com.dayana.viajaya.dto;

import com.dayana.viajaya.entities.Usuario;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ConfirmacionReservaDTO {

    private Integer reservaId;

    private String codigo;

    private String servicio;

    private String destino;

    private LocalDate fechaReserva;

    private BigDecimal valor;

    private String estado;

    private Usuario titular;

    /** Vuelo reservado y fecha del viaje; solo aparece si la reserva corresponde a un vuelo. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private VueloReservado vuelo;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class VueloReservado {

        private Integer id;

        private String aerolinea;

        private String origen;

        private String destino;

        private LocalDate fechaSalida;

        private LocalTime horaSalida;
    }
}
