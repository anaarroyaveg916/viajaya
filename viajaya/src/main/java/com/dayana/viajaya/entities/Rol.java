package com.dayana.viajaya.entities;

/**
 * Rol de un usuario. Todo usuario nuevo es CLIENTE. Un ADMINISTRADOR además puede listar todos los
 * usuarios y reservas, usar el CRUD de reservas y crear, modificar o eliminar vuelos.
 * El rol no se asigna desde la API: se cambia en la base (ver database/roles_usuarios.sql).
 */
public enum Rol {
    CLIENTE,
    ADMINISTRADOR
}
