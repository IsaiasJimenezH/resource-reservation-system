# Sistema distribuido de reserva de recursos

Versión de portafolio de un proyecto académico en equipo.

Aplicación distribuida en Java para administrar funcionarios, recursos y reservas.
Utiliza Swing con MVC, un backend multiusuario mediante sockets e hilos, persistencia
en MySQL y alertas asincrónicas entre usuarios conectados.

## Funcionalidades

- Administración de funcionarios, recursos y reservas mediante una interfaz Swing.
- Arquitectura cliente-servidor con comunicación por sockets y manejo concurrente de clientes.
- Persistencia de datos en MySQL y alertas asincrónicas.
- Extracción inteligente de reservas mediante una configuración local de Gemini.

## Arquitectura

| Módulo | Responsabilidad |
| --- | --- |
| `frontend/` | Interfaz de usuario Swing y controladores MVC |
| `backend/` | Lógica de negocio, persistencia y servidor de sockets |
| `shared/` | Modelos y contratos compartidos entre cliente y servidor |
| `database/` | Esquema SQL y documentación de la persistencia |
| `docs/` | Documentación técnica del proyecto |

## Integrantes

- Isaias Jimenez Herrera
- Isaac Alfaro Herrera
- Carlos Mendez Campos

## Requisitos

- JDK 21
- IntelliJ IDEA
- Maven
- MySQL 8

## Ejecución

1. Abrir el `pom.xml` de la raíz como proyecto Maven y seleccionar JDK 21.
2. Ejecutar `database/reservas.sql` en MySQL.
3. Copiar `backend/src/main/resources/database.properties.example` como
   `database.properties` y configurar la conexión local.
4. Ejecutar `proyecto.backend.BackendApplication`.
5. Sin detener el backend, ejecutar `proyecto.frontend.FrontendApplication`.

Credenciales administrativas de demostración (usar únicamente en un entorno local):

- Usuario: `111`
- Contraseña: `111`

La extracción inteligente de reservas requiere una clave local de Gemini en
`GEMINI_API_KEY` o en un archivo `ai.properties`. Las claves y configuraciones
locales están excluidas de Git.

## Pruebas

```bash
mvn clean verify
```

## Repositorio

[resource-reservation-system](https://github.com/IsaiasJimenezH/resource-reservation-system.git)
