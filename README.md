# Proyecto 2 - Sistema de Reserva de Recursos

Nueva versión distribuida del sistema del Proyecto 1.

## Módulos

- `shared`: entidades y mensajes compartidos por frontend y backend.
- `backend`: lógica, persistencia MySQL y servidor de sockets.
- `frontend`: presentación Swing/MVC y proxy del servicio remoto.
- `database`: script de creación de la base de datos.

## Requisitos

- Java 21
- Maven
- MySQL 8

## Verificación inicial

```bash
mvn verify
```

Las credenciales reales de MySQL se guardan únicamente en el archivo local
`backend/src/main/resources/database.properties`, que está excluido de Git.
