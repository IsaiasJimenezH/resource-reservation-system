# Proyecto 2 - Sistema de Reserva de Recursos

Versión distribuida del Proyecto 1. Se conservan sus entidades, MVC, formularios
`.form`, iconos y reportes, ahora separados en frontend, backend y código compartido.

## Estado real

- `shared`: entidades serializables, `ReservaService` y protocolo SYNC/ASYNC.
- `backend`: servidor multiusuario, reglas de negocio, DAOs y persistencia MySQL.
- `frontend`: presentación MVC, `ServiceProxy`, dos sockets y recepción asincrónica.
- `database/reservas.sql`: esquema MySQL entregable.
- `docs`: configuración, contrato y decisiones de arquitectura.

El frontend nunca depende de JDBC. `ServiceProxy` usa `SocketTransport`: un canal
SYNC para peticiones y respuestas y otro ASYNC para alertas. Al confirmar una
reserva, el backend la notifica a todos los demás usuarios conectados. Las pantallas
ejecutan las operaciones remotas y la generación de reportes fuera del EDT de Swing.

## Primeros pasos en IntelliJ

1. Abrir el **pom.xml de esta raíz** como proyecto Maven, no un módulo separado.
2. Seleccionar JDK 21 y recargar Maven. Deben aparecer shared, backend y frontend.
   Si el IDE conserva el módulo viejo, quitar su registro del IDE, no borrar código.
3. Ejecutar verify en la ventana Maven, proyecto raíz, Lifecycle.
   Con Maven instalado en terminal: `mvn clean verify`.
4. Configurar MySQL según [docs/PERSISTENCIA_MYSQL.md](docs/PERSISTENCIA_MYSQL.md).

Los .form se mantienen para GUI Designer de IntelliJ. Maven compila Java y corre
pruebas, pero **no instrumenta formularios ni verifica visualmente las pantallas**.
Para ejecutarlas en IntelliJ usar su compilador con GUI Designer, sin delegar a
Maven. Si el plugin no está disponible, acordar la instrumentación antes del
empaquetado. forms_rt por sí solo no genera las vistas.

Puntos de entrada:

- backend: proyecto.backend.BackendApplication.
- frontend: proyecto.frontend.FrontendApplication, delega a proyecto.Application.

## MySQL y Git

Usar MySQL 8.0.16 o posterior y acordar la misma versión entre compañeros.
Seguir [database/README.md](database/README.md). El script crea un esquema vacío;
no importa XML ni instala cuentas de la aplicación.

Solo backend tendrá credenciales. Copiar localmente
backend/src/main/resources/database.properties.example a database.properties
en la misma carpeta y completar los valores. El archivo real está ignorado por Git.
`Database` lee esa configuración únicamente desde el backend.

La extracción inteligente usa Gemini mediante el endpoint compatible con OpenAI.
Configurar `GEMINI_API_KEY` en el entorno del backend o copiar `ai.properties.example`
como `ai.properties` y completar `gemini_api_key`. El archivo real está ignorado por
Git y nunca debe subirse al repositorio.

Ramas de tareas -> PR a desarrollo -> versión revisada a main.
No usar prefijo codex/. Nunca subir claves, .idea, target ni datos locales.
La CI ejecuta Surefire (*Test), Failsafe (*IT), separación de módulos y SQL en
una instancia MySQL desechable.

Las pruebas Surefire cubren lógica sin infraestructura. Las pruebas Failsafe cubren
MySQL, servidor, sockets, concurrencia y alertas. La extracción IA requiere una
clave local de Gemini y no se invoca en CI.
