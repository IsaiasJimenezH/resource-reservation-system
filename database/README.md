# Esquema común MySQL v1

En Workbench, conectado a tu servidor local, abrir reservas.sql y ejecutarlo
**una sola vez en una base nueva**. Actualizar Schemas y comprobar SistemaReservas
y sus siete tablas. No ejecutar sobre una base de otro proyecto.
No contiene DROP ni modifica tablas existentes: la segunda ejecución falla en
CREATE TABLE. Cambios posteriores requieren migraciones revisadas; no borrar la base.

## Modelo

| Java | Tabla / relación |
| --- | --- |
| Usuario | usuario: id, clave (hash), rol |
| Funcionario extends Usuario | funcionario.id referencia usuario.id; alta/baja atómicas |
| Categoria | categoria |
| Recurso.categoria | recurso.categoria_id |
| Reserva.funcionario | reserva.funcionario_id |
| Reserva.recursos | reserva_recurso, N:M |
| IDs de categoría/reserva | secuencia: infraestructura, no entidad de pantalla |

Actividad sigue siendo texto de Reserva; no crear otra entidad Actividad.
SolicitudReserva y ReservaExtraccion no son tablas. Alertas solo en memoria del frontend.
IDs exactos (collation binaria), normalizar/validar en Service.
Límites: IDs 64, nombre/descripción/actividad 255, teléfono 30 caracteres.
Fechas/horas: LocalDate/LocalTime, precisión de segundos.

## Credenciales y datos iniciales

El script no instala cuentas ni claves predecibles. La tarea MySQL debe incluir
inicialización explícita del primer administrador y datos sintéticos de prueba.
Guardar hashes PBKDF2 en usuario.clave (algoritmo, iteraciones, salt aleatorio y hash
codificados juntos). No almacenar claves en texto plano ni comparar texto en SQL.
Ese formato es interno del backend. No copiar las claves 111/222 del XML demo.

Crear localmente con un administrador MySQL un usuario reservas_app limitado a
SELECT/INSERT/UPDATE/DELETE en SistemaReservas.*, con contraseña propia.
No subirla a Git ni enviarla al frontend. Los usuarios MySQL y los usuarios de
la tabla usuario son distintos.

## Reglas de implementación

- Database abre una Connection por unidad de trabajo; no conexión estática entre
  hilos. DAOs reciben la misma conexión para una transacción.
- PreparedStatement, try-with-resources, rollback ante error y cierre de recursos.
- Funcionario: modificar usuario y funcionario atómicamente, rol FUNCIONARIO,
  ID inmutable. Validar límites de longitud y datos obligatorios.
- Reservar: un recurso por categoría distinta; validar fecha/horas y existencia.
- Concurrencia: transacción, bloquear filas de todos los recursos candidatos por
  ID en orden estable con SELECT FOR UPDATE, comprobar traslapes con lectura
  actual/bloqueante e insertar reserva y detalles. Coordinar los mismos bloqueos
  con ediciones/bajas de recursos. Validar antes de la transacción no basta.
- Traslape: mismo recurso y fecha, estado ACTIVA, inicio < otroFin y fin > otroInicio.
  Intervalos contiguos son válidos. Manejar deadlocks/rollback sin éxito falso.
- ID: leer secuencia FOR UPDATE, incrementar y crear registro en la misma
  transacción. Formatos CAT-%06d y RES-%06d, nunca MAX+1 multiusuario.
- Cancelación: cambiar estado, no borrar; solo propietario y fecha posterior a hoy.
- No borrar funcionarios/recursos con reservas incluso canceladas, ni categorías
  con recursos. Foreign keys RESTRICT respaldan la regla.
- Notificar ReservaCreada solo después del COMMIT.

schema-smoke.sql contiene datos sintéticos con ROLLBACK y es para una instancia
desechable/CI. No ejecutarlo en una base de datos real del usuario.
