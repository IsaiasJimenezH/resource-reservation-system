-- SOLO instancia desechable. Datos sintéticos, rollback al terminar.
USE SistemaReservas;
DELIMITER //
CREATE PROCEDURE schema_smoke()
BEGIN
    DECLARE rejected BOOLEAN DEFAULT FALSE;
    DECLARE rows_found INT DEFAULT 0;
    DECLARE EXIT HANDLER FOR SQLEXCEPTION BEGIN ROLLBACK; RESIGNAL; END;
    START TRANSACTION;
    INSERT INTO usuario VALUES ('TEST-F', 'hash-sintetico-no-autenticable', 'FUNCIONARIO');
    INSERT INTO funcionario VALUES ('TEST-F', 'Prueba', '88889999');
    INSERT INTO categoria VALUES ('TEST-C', 'Sala');
    INSERT INTO recurso VALUES ('TEST-R', 'TEST-C', 'Sala 1');
    INSERT INTO reserva VALUES ('TEST-RES', 'TEST-F', 'Reunión', '2030-01-02', '08:00:00', '09:00:00', 'ACTIVA');
    INSERT INTO reserva_recurso VALUES ('TEST-RES', 'TEST-R');
    SELECT COUNT(*) INTO rows_found FROM reserva r
        JOIN reserva_recurso rr ON rr.reserva_id = r.id
        JOIN recurso rec ON rec.id = rr.recurso_id
        JOIN categoria c ON c.id = rec.categoria_id
        JOIN funcionario f ON f.id = r.funcionario_id
        JOIN usuario u ON u.id = f.id
        WHERE r.id = 'TEST-RES' AND c.descripcion = 'Sala';
    IF rows_found <> 1 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Fallo en relaciones'; END IF;
    BEGIN
        DECLARE CONTINUE HANDLER FOR 1452 SET rejected = TRUE;
        INSERT INTO recurso VALUES ('TEST-INVALID', 'NO-EXISTE', 'Inválido');
    END;
    IF NOT rejected THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'FK no aplicada'; END IF;
    SET rejected = FALSE;
    BEGIN
        DECLARE CONTINUE HANDLER FOR 1062 SET rejected = TRUE;
        INSERT INTO reserva_recurso VALUES ('TEST-RES', 'TEST-R');
    END;
    IF NOT rejected THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Duplicado permitido'; END IF;
    SET rejected = FALSE;
    BEGIN
        DECLARE CONTINUE HANDLER FOR 3819 SET rejected = TRUE;
        INSERT INTO reserva VALUES ('TEST-HORA', 'TEST-F', 'Horario inválido', '2030-01-02', '10:00:00', '09:00:00', 'ACTIVA');
    END;
    IF NOT rejected THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'CHECK horario no aplicado'; END IF;
    SET rejected = FALSE;
    BEGIN
        DECLARE CONTINUE HANDLER FOR 1451 SET rejected = TRUE;
        DELETE FROM recurso WHERE id = 'TEST-R';
    END;
    IF NOT rejected THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Borrado de recurso reservado permitido'; END IF;
    UPDATE reserva SET estado = 'CANCELADA' WHERE id = 'TEST-RES';
    SELECT COUNT(*) INTO rows_found FROM reserva_recurso WHERE reserva_id = 'TEST-RES';
    IF rows_found <> 1 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Cancelacion elimino detalles'; END IF;
    ROLLBACK;
    SELECT COUNT(*) INTO rows_found FROM usuario WHERE id = 'TEST-F';
    IF rows_found <> 0 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Rollback no aplicado'; END IF;
END//
DELIMITER ;
CALL schema_smoke();
DROP PROCEDURE schema_smoke;
SELECT 'Schema OK: relaciones, FK, duplicados, horario, RESTRICT y rollback' AS resultado;
