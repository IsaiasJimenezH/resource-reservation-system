# Contrato común v2 - dos sockets

## Decisiones ya tomadas para evitar implementaciones incompatibles

Java 21, Maven, Swing/MVC con .form, JDBC/DAOs y MySQL. Sin Spring, Hibernate ni
REST: se conservan el estilo y las clases del Proyecto 1. Estos contratos son
decisiones de organización del equipo, no nombres de clases impuestos por el profesor.

Dependencias permitidas: frontend -> shared y backend -> shared. Nunca frontend
-> backend, JDBC o Data. Backend no importa Swing/presentation. Shared no importa
frontend/backend. JAXB en shared es compatibilidad temporal con XML, no acceso a
datos; retirarlo en un PR coordinado después de sustituir las pruebas XML por MySQL.

Entidades únicas en proyecto.logic: Usuario, Funcionario, Categoria, Recurso,
Reserva, SolicitudReserva, ReservaExtraccion, Rol y EstadoReserva. No duplicarlas.
Sesion vive solo en frontend. Usuario.clave no se serializa dentro de entidades;
las claves de ingreso/cambio viajan como argumentos explícitos. Esto no cifra la red:
usar solo una red de laboratorio confiable, no publicar el puerto en Internet.

## Contrato de servicio

La autoridad de firmas es shared/.../logic/ReservaService.java. Backend implementa
Service; presentación recibe ReservaService; ServiceProxy implementa el mismo
contrato. Todas las operaciones están enumeradas en Operation (23). Un test detecta
si alguien cambia una firma sin actualizar el protocolo.

- original == null significa alta; en edición original identifica por ID inmutable.
- Las entidades recibidas son copias. Resolver contra datos persistidos por ID.
  Nunca confiar en estado, propietario, rol o clave enviados dentro de una entidad.
- Filtros vacíos/null significan sin filtro donde ya lo permite el Proyecto 1.
- Consultas devuelven listas/mapas vacíos, no null. Métodos void devuelven resultado null.
- Reservar devuelve la reserva completa con funcionario y recursos/categorías.
- Cancelar no elimina; solo futuras (fecha posterior a hoy), propias y activas.
- Estadísticas conservan el formato existente: recursos por descripción de categoría,
  actividades por lunes ISO de cada semana; contar solo reservas activas del intervalo
  inclusivo. Sin nuevas etiquetas/formato sin coordinar con presentación.
- Calendario conserva List<List<String>>, misma disposición utilizada por su Model.
- No exponer findUser, store ni getUsuarios por red.

## Autenticación y permisos (a implementar en comunicación)

Dos conexiones TCP (SYNC/ASYNC) representan una sesión, vinculadas por sid.
Antes de LOGIN por SYNC no se acepta otra operación.
Guardar el usuario autenticado en ClientHandler; nunca en una variable global de Service.
Un segundo LOGIN exige cerrar la sesión/conexión anterior. Al salir/cancelar login,
cerrar ambos sockets y limpiar listeners/alertas. Clave nueva exige la clave actual.

| Operaciones | Permiso |
| --- | --- |
| LOGIN | sin sesión, valida credenciales |
| CHANGE_PASSWORD | usuario autenticado, solo su propio ID |
| buscar/guardar/borrarFuncionario | administrador |
| guardar/borrarCategoria, guardar/borrarRecurso | administrador |
| RESERVAR, RESERVAS_DE, CANCELAR_RESERVA, EXTRAER_RESERVA | funcionario, solo sus reservas |
| GET_FUNCIONARIOS | administrador: todos; funcionario: solo su registro |
| buscar/get categorías, buscar/get recursos | cualquier sesión autenticada |
| actividadesSemana, calendario, estadísticas | cualquier sesión autenticada |
| GET_RESERVAS | administrador: todas; funcionario: solo propias |

La ocultación de botones no da seguridad. El dispatcher valida sesión/permisos y
sustituye el funcionario/usuario de la petición por el autenticado donde corresponda.
Service debe validar las reglas de negocio y DAOs la integridad. El Service XML
heredado no implementa esta capa de permisos ni es thread-safe; no exponerlo como
servidor de producción. Para probar sockets antes de MySQL usar un doble en pruebas.

## Mensajes y transporte

ObjectInputStream/ObjectOutputStream con Connect/Connected para abrir cada canal,
Request/Response exclusivamente por SYNC y ReservaCreada exclusivamente por ASYNC.
serialVersionUID=1 y Request.VERSION=2. No enviar objetos Throwable ni conexiones.
La secuencia de conexión, login, join, cierre y reparto de clases está definida en
[DOS_SOCKETS.md](DOS_SOCKETS.md), que reemplaza el diseño anterior de canal único.

- Request: version, UUID id, Operation y Object[] arguments en orden de ReservaService.
- Response: mismo requestId, result o ErrorInfo(code,message), nunca ambos.
- ReservaCreada: UUID eventId + Reserva completa; sin requestId porque es asincrónica.
- RpcTransport.exchange correlaciona Response con Request; ServiceProxy traduce
  ErrorInfo a ServiceException.getCodigo(). Códigos: AUTH, FORBIDDEN, VALIDATION,
  NOT_FOUND, CONFLICT, INTERNAL, NETWORK, TIMEOUT, PROTOCOL_ERROR, NOT_IMPLEMENTED.
- En el cliente, exchange serializa envío y recepción SYNC con un lock dedicado;
  SocketMonitor es el único lector ASYNC. Nunca mezclar eventos con respuestas.
- Timeout configurable en peticiones SYNC; fallar al desconectar y desbloquear
  lecturas cerrando sockets. No reintentar RESERVAR automáticamente tras
  timeout (el servidor pudo confirmar); primero consultar las reservas propias.
- Crear ObjectOutputStream y flush del encabezado antes de ObjectInputStream en ambos
  extremos. Sincronizar escrituras y usar reset para no enviar objetos cacheados viejos.
- Instalar ObjectInputFilter en ambos lados antes de readObject: allowlist de entidades,
  mensajes y tipos Java utilizados; límites de bytes, arrays, profundidad y referencias.
  Validar elementos de listas, tamaños y nulls: Operation valida solo tipos superiores.
- Un hilo por cliente o ExecutorService acotado en backend. Registrar/quitar conexiones
  de forma segura y cerrar streams/sockets en finally. No bloquear otros clientes por
  uno desconectado ni compartir una Connection JDBC entre hilos.
- Configuración prevista: backend.host=127.0.0.1, backend.port=5050 y timeout por
  propiedades JVM. Al usar máquinas distintas, frontend apunta a IP del servidor,
  backend escucha en interfaz de LAN. MySQL mantiene su puerto 3306 solo en backend.

## Eventos y GUI

Después del COMMIT, la capa servidor envía ReservaCreada a las conexiones activas
de otros usuarios, excluyendo el ID del creador. Un fallo notificando no revierte
una reserva confirmada. Conectar el resultado de RESERVAR al broadcaster en el
dispatcher; no poner sockets dentro de los DAOs.

El frontend registra addReservaListener antes de operar. RpcTransport llama fuera
del EDT; usar SwingUtilities.invokeLater al cambiar modelos/componentes.
Las peticiones bloqueantes van en SwingWorker, no en el EDT. Mostrar errores y
restaurar botones al terminar. Nunca conectar una pantalla directamente al backend.

Las alertas son una lista en memoria de la sesión, deduplicada por eventId. Panel
a la derecha, fuera de JTabbedPane, visible en todas las pestañas. Ver detalle en
popup; descartar con confirmación elimina únicamente del modelo local, sin RPC.
No crear operación DELETE_ALERT ni llamar cancelarReserva para descartar.

## Cambios al contrato

Quien necesite una firma/campo nuevo abre primero un PR pequeño a desarrollo con
motivo y pruebas. Otro integrante revisa. Todos actualizan sus ramas después de
integrarlo; no mantener tres versiones distintas de shared. Una incompatibilidad
de mensajes exige incrementar VERSION coordinadamente.
