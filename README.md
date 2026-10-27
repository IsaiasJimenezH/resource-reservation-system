# Proyecto 2 - Sistema de Reserva de Recursos

Base distribuida del Proyecto 1 (commit c2db0d3). Se conservan sus entidades, MVC,
formularios .form, iconos y pruebas. El Proyecto 1 original no se modifica.
La carpeta temporal base-proyecto1 ya no se utiliza.

## Estado real

La **estructura común está preparada para repartir el trabajo**, no es todavía el
Proyecto 2 terminado.

- shared: entidades serializables, ReservaService y protocolo v2 (SYNC/ASYNC).
- backend: lógica heredada; persistencia XML temporal para regresión.
- frontend: MVC existente y ServiceProxy, sin dependencia de backend ni JDBC.
- database/reservas.sql: esquema MySQL común.
- docs: contrato, responsabilidades y pasos de integración.

**Pendiente:** DAOs/MySQL, sockets e hilos, servidor multiusuario, alertas, manejo
asíncrono de las pantallas y empaquetado de los dos ejecutables.
La base de dos canales está definida en [docs/DOS_SOCKETS.md](docs/DOS_SOCKETS.md);
sus mensajes y pruebas ya existen, pero los sockets reales siguen pendientes.
El proxy usa PendingTransport y reporta NOT_IMPLEMENTED hasta conectar
SocketTransport. El backend inicial no inicia un servidor ficticio.
No presentar esta base como aplicación distribuida funcional.

## Primeros pasos en IntelliJ

1. Abrir el **pom.xml de esta raíz** como proyecto Maven, no un módulo separado.
2. Seleccionar JDK 21 y recargar Maven. Deben aparecer shared, backend y frontend.
   Si el IDE conserva el módulo viejo, quitar su registro del IDE, no borrar código.
3. Ejecutar verify en la ventana Maven, proyecto raíz, Lifecycle.
   Con Maven instalado en terminal: `mvn clean verify`.
4. Leer [reparto del trabajo](docs/TRABAJO_EN_EQUIPO.md) y
   [contrato común](docs/CONTRATO.md) antes de crear la rama individual.

Los .form se mantienen para GUI Designer de IntelliJ. Maven compila Java y corre
pruebas, pero **no instrumenta formularios ni verifica visualmente las pantallas**.
Para ejecutarlas en IntelliJ usar su compilador con GUI Designer, sin delegar a
Maven. Si el plugin no está disponible, acordar la instrumentación antes del
empaquetado. forms_rt por sí solo no genera las vistas.

Puntos de entrada reservados para terminar la conexión:

- backend: proyecto.backend.BackendApplication.
- frontend: proyecto.frontend.FrontendApplication, delega a proyecto.Application.

## MySQL y Git

Usar MySQL 8.0.16 o posterior y acordar la misma versión entre compañeros.
Seguir [database/README.md](database/README.md). El script crea un esquema vacío;
no importa XML ni instala cuentas de la aplicación.

Solo backend tendrá credenciales. Copiar localmente
backend/src/main/resources/database.properties.example a database.properties
en la misma carpeta y completar los valores. El archivo real está ignorado por Git.
Database, pendiente en la tarea MySQL, leerá esa configuración.

Ramas de tareas -> PR a desarrollo -> versión revisada a main.
No usar prefijo codex/. Nunca subir claves, .idea, target ni datos locales.
La CI ejecuta Surefire (*Test), Failsafe (*IT), separación de módulos y SQL en
una instancia MySQL desechable.

Las pruebas actuales cubren XML, PDF, serialización y proxy con transporte
simulado; **no prueban todavía MySQL desde Java ni sockets reales**.
La extracción IA heredada usa un endpoint de demostración y no se invoca en CI.
