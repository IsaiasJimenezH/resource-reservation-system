# Proyecto 2 - Sistema de Reserva de Recursos

Proyecto 2 construido a partir del sistema del Proyecto 1. La migración distribuida está pendiente.

## Base recuperada

`base-proyecto1` contiene una copia de los archivos versionados del Proyecto 1
(commit `c2db0d3`): código Java, formularios, iconos, dependencias y pruebas.
El proyecto original no se modifica. No se copian `.git`, `target`, configuraciones
personales del IDE ni datos locales de usuarios.

Recargar el `pom.xml` raíz en IntelliJ e iniciar `proyecto.Application` del módulo
`base-proyecto1` para trabajar con la aplicación original. Usar como directorio
de trabajo la carpeta `base-proyecto1`. Todavía usa XML; MySQL y sockets no están
implementados. La compilación Maven no verifica visualmente los formularios Swing.

Las entidades existentes se revisarán y trasladarán a `shared`, no se recrearán.
Las pantallas pasarán a `frontend`, y la lógica y persistencia a `backend`.
El módulo temporal se retirará cuando finalice esa migración.

## Trabajo en equipo

`main` conserva avances estables. Las ramas de tareas se crean desde `desarrollo`
y se integran mediante Pull Requests con base `desarrollo`. Los avances revisados
pasan de `desarrollo` a `main`. Antes de repartir funcionalidades, integrar en
`desarrollo` el modelo común y los contratos del servicio revisados por el equipo.

## Módulos

- `base-proyecto1`: aplicación original compilable, base temporal de la migración.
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
