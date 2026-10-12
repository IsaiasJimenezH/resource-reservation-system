-- Esquema compartido v1. MySQL 8.0.16+ (CHECK aplicado), InnoDB, utf8mb4.
-- No borra datos ni modifica esquemas existentes. Ejecutar UNA vez en una BD nueva.
CREATE DATABASE IF NOT EXISTS SistemaReservas
    CHARACTER SET utf8mb4 COLLATE utf8mb4_bin;
USE SistemaReservas;

CREATE TABLE usuario (
    id VARCHAR(64) NOT NULL,
    clave VARCHAR(255) NOT NULL COMMENT 'Hash PBKDF2; nunca contraseña en texto plano',
    rol ENUM('ADMINISTRADOR', 'FUNCIONARIO') NOT NULL,
    PRIMARY KEY (id)
) ENGINE=InnoDB;

CREATE TABLE funcionario (
    id VARCHAR(64) NOT NULL,
    nombre VARCHAR(255) NOT NULL,
    telefono VARCHAR(30) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_funcionario_usuario FOREIGN KEY (id) REFERENCES usuario(id)
) ENGINE=InnoDB;

CREATE TABLE categoria (
    id VARCHAR(64) NOT NULL,
    descripcion VARCHAR(255) NOT NULL,
    PRIMARY KEY (id)
) ENGINE=InnoDB;

CREATE TABLE recurso (
    id VARCHAR(64) NOT NULL,
    categoria_id VARCHAR(64) NOT NULL,
    descripcion VARCHAR(255) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_recurso_categoria FOREIGN KEY (categoria_id) REFERENCES categoria(id)
) ENGINE=InnoDB;

CREATE TABLE reserva (
    id VARCHAR(64) NOT NULL,
    funcionario_id VARCHAR(64) NOT NULL,
    actividad VARCHAR(255) NOT NULL,
    fecha DATE NOT NULL,
    hora_inicio TIME NOT NULL,
    hora_fin TIME NOT NULL,
    estado ENUM('ACTIVA', 'CANCELADA') NOT NULL DEFAULT 'ACTIVA',
    PRIMARY KEY (id),
    CONSTRAINT fk_reserva_funcionario FOREIGN KEY (funcionario_id) REFERENCES funcionario(id),
    CONSTRAINT ck_reserva_horas CHECK (
        hora_inicio >= '00:00:00' AND hora_fin < '24:00:00' AND hora_fin > hora_inicio
    ),
    INDEX ix_reserva_fecha_estado (fecha, estado)
) ENGINE=InnoDB;

CREATE TABLE reserva_recurso (
    reserva_id VARCHAR(64) NOT NULL,
    recurso_id VARCHAR(64) NOT NULL,
    PRIMARY KEY (reserva_id, recurso_id),
    CONSTRAINT fk_rr_reserva FOREIGN KEY (reserva_id) REFERENCES reserva(id),
    CONSTRAINT fk_rr_recurso FOREIGN KEY (recurso_id) REFERENCES recurso(id)
) ENGINE=InnoDB;

-- Sustituye max(id)+1; el Service asigna CAT-%06d y RES-%06d.
-- SELECT ... FOR UPDATE + UPDATE en la MISMA transacción que la inserción.
CREATE TABLE secuencia (
    nombre VARCHAR(30) NOT NULL,
    siguiente BIGINT NOT NULL,
    PRIMARY KEY (nombre),
    CONSTRAINT ck_secuencia_positiva CHECK (siguiente > 0)
) ENGINE=InnoDB;
INSERT INTO secuencia (nombre, siguiente) VALUES ('categoria', 1), ('reserva', 1);
