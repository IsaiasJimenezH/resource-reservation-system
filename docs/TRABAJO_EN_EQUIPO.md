# Reparto e integración

Propuesta por tres frentes; asignar nombres juntos antes de empezar. Si son más o
menos integrantes, repartir subtareas manteniendo un responsable por carpeta.
No se ha contactado a compañeros ni se han creado sus ramas por ellos.

## 1. MySQL y lógica - rama persistencia-mysql

Propiedad: backend/proyecto/data, backend/proyecto/logic, database, pruebas backend.

- Crear Database y DAOs de Usuario, Funcionario, Categoria, Recurso y Reserva con
  PreparedStatement, siguiendo ejemplos del profesor; reemplazar Data XML en Service.
- Usar el esquema común sin cambiar entidades ni firmas de ReservaService.
- Implementar transacciones, secuencias, bloqueos para reservas simultáneas,
  validaciones, claves hash e inicialización explícita del administrador.
- Mantener reportes/calendario/IA desde el Service; no mover lógica a la GUI.
- Pruebas JUnit de reglas y *IT con MySQL: CRUD, login/cambio de clave, persistencia
  tras reiniciar, rollback de reserva parcial y dos reservas simultáneas del mismo recurso.
- Retirar XML del código de producción al completar la migración; coordinar quitar JAXB
  de shared con el integrador. No borrar pruebas sin sustituir su cobertura.

Entregable: Service funcional con MySQL, independiente de sockets y sin interfaz gráfica.
Se puede desarrollar y probar sin esperar a comunicación.

## 2. Comunicación - rama comunicacion-sockets

Propiedad: backend/proyecto/server (nuevo), BackendApplication, frontend/proyecto/proxy.

- Implementar SocketTransport sobre RpcTransport; sustituir PendingTransport al
  completar la conexión. ServiceProxy ya traduce las 23 operaciones.
  Seguir [DOS_SOCKETS.md](DOS_SOCKETS.md): SYNC/ASYNC unidos por sid, protocolo v2.
- Server, ClientHandler y dispatcher limitado a Operation; autenticación por conexión,
  permisos del contrato, filtros de deserialización, errores y cierre de conexiones.
- Permitir inyectar ReservaService al servidor para probar sin MySQL. En producción
  BackendApplication usa Service MySQL; nunca el XML en un servidor multiusuario.
- Broadcaster de ReservaCreada después de RESERVAR exitoso/COMMIT; SocketMonitor
  lee ASYNC, exchange usa SYNC, listeners y cierre conjunto de los dos sockets.
- *IT de sockets reales en puerto efímero con al menos dos clientes; comprobar notificación
  al otro usuario, no al creador, permisos, separación de canales, join inválido y desconexión.

Entregable: cliente y servidor interoperables; pruebas con doble de ReservaService
permiten avanzar antes de integrar MySQL. No cambiar pantallas desde esta rama.

## 3. Presentación y alertas - rama frontend-alertas

Propiedad: frontend/proyecto/presentation, Application, frontend/resources, pruebas GUI/modelos.

- Conservar pantallas y funciones del Proyecto 1, MVC y .form.
- Inyectar ReservaService en controladores (ya preparado). Para pruebas usar un doble
  local al test, nunca importar backend ni agregar XML a frontend.
- Crear MVC de alertas, panel derecho permanente fuera de tabs, detalles y descarte
  con confirmación local. Actualizar con invokeLater y limpiar al terminar sesión.
- Pasar llamadas bloqueantes a SwingWorker, tratar ServiceException, desactivar/activar
  acciones mientras trabajan y no congelar el EDT.
- Coordinar con comunicación la creación/cierre del ServiceProxy y sus listeners;
  mantener un solo proxy por sesión administrando dos sockets, no uno por pestaña.
- Probar el modelo de alertas con eventos sintéticos. Validar .form en IntelliJ y
  acordar instrumentación/empaquetado para que se ejecute fuera del IDE.

Entregable: todas las pantallas anteriores adaptadas y alertas completas. No necesita
esperar MySQL para pruebas de modelos y presentación con un servicio simulado.

## Integrador (propuesta: Isaias)

Revisar PRs con otro compañero, mantener docs/contratos, resolver configuración raíz
y probar el flujo completo. Es una responsabilidad adicional, no una cuarta persona
obligatoria. Cambios a shared/pom raíz requieren coordinación antes de programar.
Las asignaciones son propuesta, no acuerdo confirmado con compañeros.

## Cómo empezar cada integrante

Después de integrar la base común en desarrollo:

```bash
git switch desarrollo
git pull --ff-only origin desarrollo
git switch -c persistencia-mysql
```

Cambiar el último nombre por la tarea elegida. Si tienen cambios locales, guardarlos
en su rama/commit antes de cambiar; nunca usar reset --hard para actualizar.

Antes del PR, desde la rama individual:

```bash
git fetch origin
git merge origin/desarrollo
mvn clean verify
git push -u origin persistencia-mysql
```

Crear PR con **base desarrollo**, explicar cambios/pruebas/pendientes y pedir revisión
a otro integrante. Resolver conflictos localmente. Squash and merge después de CI y
revisión; no push directo a main. No reutilizar la rama ya fusionada para otra tarea.
No usar nombres con codex/. No subir PDF del profesor, claves ni datos reales a Git.

Configurar en GitHub protección de main/desarrollo con al menos una aprobación y
CI obligatoria cuando el equipo esté listo. Esta base incluye CI, pero no activa
protecciones ni asigna revisores automáticamente. No saltar protecciones existentes.

## Orden de integración y criterio de terminado

1. Base común (esta etapa) en desarrollo.
2. MySQL y comunicación pueden avanzar/paralelizarse; merge de PRs pequeños con pruebas.
3. Integrar GUI y conectar listeners; revisión cruzada del contrato antes de merge.
4. Verificar dos procesos separados: backend sin UI y dos frontend; después probar
   desde dos máquinas. Confirmar persistencia al reiniciar, solicitudes simultáneas,
   alertas y descarte que no elimina reservas. No exponer MySQL al frontend.
5. Ejecutar todas las pruebas e instrumentar/empaquetar dos ejecutables. Verificar
   desde una copia limpia fuera de IntelliJ. Recién entonces PR desarrollo -> main.

La base que reciben compila, pero aún no permite usar el sistema por red.
El enunciado pide el Proyecto 1 completo más alertas: no repartir solo alertas y
olvidar login/clave, reservas, funcionarios, categorías, recursos, calendario,
actividades y estadísticas. Crear checklist de esos nueve apartados para defensa.

Referencias del equipo: enunciado Proyecto 2, TRABAJO_EN_EQUIPO.pdf, PDFs de bases
de datos/hilos y ejemplos Java del profesor. El enunciado exige Proxy/sockets/MySQL;
la guía Git sugiere base común y PRs. Usamos desarrollo como rama de integración
intermedia por acuerdo del equipo, manteniendo main para versiones estables.
