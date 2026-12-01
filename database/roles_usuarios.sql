USE viajaya;

-- =========================================================
-- VIAJAYA - ROLES DE USUARIO
-- Migración para bases que ya existían antes de esta columna.
-- Las bases nuevas creadas con viajaya_completo.sql ya la incluyen.
--
-- Sin esta columna la API no arranca bien: falla toda consulta a usuarios
-- (inicio de sesión incluido).
-- =========================================================

-- Todos los usuarios existentes quedan como CLIENTE.
ALTER TABLE usuarios
    ADD COLUMN rol VARCHAR(20) NOT NULL DEFAULT 'CLIENTE' AFTER password_hash;

-- Para nombrar un administrador (CLIENTE | ADMINISTRADOR), por ejemplo:
-- UPDATE usuarios SET rol = 'ADMINISTRADOR' WHERE correo = 'admin@viajaya.com';

DESCRIBE usuarios;
