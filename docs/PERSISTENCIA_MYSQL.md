# Persistencia MySQL del backend

Solo el backend accede a MySQL. El frontend nunca tiene referencias a la base de datos.

## Capas

```
Service (reglas de negocio, ServiceException)
  └─ DAOs (SQL con PreparedStatement: Usuario, Funcionario, Categoria, Recurso, Reserva, Secuencia)
       └─ Database (una conexión NUEVA por operación; transacciones con rollback)
            └─ MySQL (esquema database/reservas.sql)
```

- `Database.transaction(...)`: COMMIT si todo sale bien, ROLLBACK ante cualquier error, y repite
  la transacción si MySQL aborta por deadlock. `Database.read(...)`: consultas de solo lectura.
- Cada DAO recibe la `Connection` por constructor: varios DAOs comparten UNA transacción.
- Los DAOs no tienen sockets, sesiones ni notificaciones. El servidor notifica después del COMMIT.
- `Service` es seguro para varios hilos (sin estado mutable): una sola instancia atiende a todos.
- Las claves se guardan con PBKDF2 (`PasswordHasher`); la entidad devuelta nunca lleva la clave.

## Configuración local (una vez por integrante)

1. Instalar MySQL 8.0.16 o posterior (la CI usa `mysql:8.0`).
2. Ejecutar `database/reservas.sql` **una sola vez** (crea `SistemaReservas`).
3. Como administrador de MySQL, crear dos cuentas con claves propias (nunca en Git):

```sql
CREATE USER 'reservas_app'@'localhost' IDENTIFIED BY '<clave propia>';
GRANT SELECT, INSERT, UPDATE, DELETE ON SistemaReservas.* TO 'reservas_app'@'localhost';
CREATE USER 'reservas_it'@'localhost' IDENTIFIED BY '<otra clave propia>';
GRANT ALL PRIVILEGES ON `reservas\_it\_%`.* TO 'reservas_it'@'localhost';
```

`reservas_app` es la cuenta de la aplicación. `reservas_it` solo puede crear y borrar bases
cuyo nombre empiece con `reservas_it_` (las de las pruebas); no puede tocar `SistemaReservas`.
4. Copiar los archivos de ejemplo y completar las claves. Ambos están ignorados por Git:
    - `backend/src/main/resources/database.properties.example` → `database.properties`
    - `backend/src/test/resources/database-it.properties.example` → `database-it.properties`

## Primer administrador y datos de demostración

No hay cuentas ni claves por defecto. En IntelliJ, ejecutar `proyecto.logic.CrearAdministrador`
con el ID como argumento del programa y escribir la clave dos veces (mínimo 8 caracteres, distinta
del ID). Nunca sobrescribe un usuario existente. `proyecto.logic.CargarDatosDemo` carga categorías y
recursos de ejemplo (sin usuarios) y no hace nada si ya hay datos. Los funcionarios los da de alta el
administrador desde la aplicación; su clave inicial es su ID y debe cambiarla.

## Pruebas

`mvn clean verify`:
- **Surefire (`*Test`)**: unitarias, sin MySQL (validaciones, hash de claves, configuración).
- **Failsafe (`*IT`)**: con MySQL real. Cada prueba crea una base desechable `reservas_it_xxxx` con
  las tablas de `reservas.sql` y la elimina al terminar; nunca toca `SistemaReservas`.
- Sin configuración local de pruebas (`database-it.properties` o variables `IT_DB_*`), las `*IT` se
  omiten. En CI se define `REQUIRE_MYSQL_IT=true` y entonces fallan si falta MySQL.

## Cómo se evita reservar dos veces el mismo recurso

`Service.reservar` hace todo en UNA transacción READ COMMITTED:

1. Valida los datos sin abrir conexión (fecha futura, horario, categorías sin repetir).
2. Bloquea los recursos candidatos con `SELECT ... FOR UPDATE`, siempre en orden de ID (evita deadlocks).
3. Con los recursos bloqueados, consulta traslapes: `inicio_existente < fin_nuevo` y
   `fin_existente > inicio_nuevo`. Los intervalos contiguos no se traslapan.
4. Asigna un recurso libre por categoría. Si falta alguna, responde `CONFLICT` y no guarda nada.
5. Toma el ID de la tabla `secuencia` (FOR UPDATE) y guarda la reserva y sus recursos.

READ COMMITTED es necesario: con el aislamiento por defecto la consulta de traslapes vería una foto
anterior al bloqueo y permitiría reservas dobles. Las pruebas `ServiceReservasIT` lo comprueban con
hilos simultáneos.

## Errores (`ServiceException`)

| Código | Cuándo |
| --- | --- |
| `VALIDATION` | Datos inválidos o regla incumplida (fecha pasada, cancelar una reserva no futura) |
| `NOT_FOUND` | El registro ya no existe |
| `CONFLICT` | ID repetido, borrar algo en uso, sin recursos disponibles, reserva ya cancelada |
| `AUTH` | ID o clave incorrectos |
| `FORBIDDEN` | Cancelar una reserva de otro funcionario |
| `INTERNAL` | Falla de la base de datos (mensaje genérico; el detalle queda en el log del servidor) |

## Para el servidor (comunicación)

- `new Service()` lee `database.properties`. Una sola instancia sirve a todos los hilos.
- `reservar` devuelve la `Reserva` ya confirmada: se puede notificar a los demás clientes al retornar.
- Los permisos por rol los decide el dispatcher; el `Service` solo valida reglas de negocio y que la
  reserva que se cancela pertenezca al funcionario indicado.

## Problemas frecuentes

- `Access denied`: la clave de `database.properties` o `database-it.properties` no coincide con MySQL.
- `Unknown database 'SistemaReservas'`: falta ejecutar `reservas.sql`.
- Pruebas `*IT` omitidas: falta `database-it.properties` en `backend/src/test/resources`.
- `No se encontró database/reservas.sql`: ejecutar las pruebas desde el módulo `backend`, o pasar
  `-Dreservas.sql=<ruta completa>`.