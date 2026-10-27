# Base de comunicación v2: guía para el responsable de la parte 2

Decisión: seguir el esquema SYNC/ASYNC del profesor (ejemplo Personas-3).
Dos conexiones TCP al MISMO puerto del servidor, no dos servidores.
Una sesión y un Worker administran ambos sockets. El frontend mantiene un proxy.

## Qué está hecho y qué falta

Hecho: Channel, Connect y Connected serializables con validación, Request.VERSION=2,
tests de esos mensajes, firmas existentes de ReservaService y RpcTransport intactas.
No se implementan aquí sockets reales, Server, Worker, SocketMonitor ni registro
de sesiones. PendingTransport sigue fallando explícitamente. Esta base no proporciona
todavía comunicación ni seguridad de sesión: esas comprobaciones debe hacerlas el servidor.

Es una adaptación del enfoque del profesor, no copia binaria de su protocolo:
usamos objetos Connect/Connected/Request/Response en vez de constantes writeInt.
No mezclar ambos formatos en un mismo extremo. Actualizar cliente y servidor juntos;
v1 (canal único) queda reemplazado. MySQL y las firmas de negocio no cambian.

## Secuencia exacta acordada

1. Cliente abre SYNC. En ambos extremos: ObjectOutputStream, flush del encabezado,
   ObjectInputStream y filtro de deserialización antes de leer objetos.
2. Cliente envía Connect.sync(). Servidor responde Connected.accepted(sid).
   sid lo genera el servidor con SecureRandom (al menos 32 bytes aleatorios,
   codificados Base64 URL). No es ID de usuario ni una contraseña.
3. Sobre SYNC: Request(LOGIN, id, clave) y Response. Worker guarda usuario autenticado.
   Hasta login exitoso, rechazar cualquier operación distinta de LOGIN.
4. Tras LOGIN exitoso el transporte abre el segundo socket y envía Connect.async(sid).
   El servidor acepta solo sid existente, autenticado, activo y aún sin socket ASYNC.
   Vincular atómicamente para impedir dos joins. Responder Connected.accepted(mismoSid)
   ANTES de habilitar el envío de eventos; ante rechazo, Connected.rejected y cerrar
   el socket entrante sin desconectar ni reemplazar una sesión válida ya vinculada.
5. SocketMonitor lee solo ASYNC y entrega ReservaCreada a los listeners. SYNC
   transporta solo Request/Response, nunca ReservaCreada. La sesión queda lista
   cuando ambos canales están vinculados; antes, permitir LOGIN pero no operaciones
   normales. Una respuesta de login no significa por sí sola que el join terminó.
6. SocketTransport.exchange(LOGIN) no devuelve éxito a la GUI hasta completar
   el join. Si falla el join, cerrar ambos canales y reportar error.
7. Registrar addReservaListener solo agrega un listener local: NO abre sockets ni
   inicia otro lector. Guardar eventos recibidos tras el join y antes del primer
   listener en una cola acotada por sesión; al registrarlo entregar en orden.
   Si se llena, fallar explícitamente y cerrar, nunca perder alertas silenciosamente.
8. Al cerrar cualquiera de los dos canales, invalidar sid y cerrar el otro,
   retirar Worker, limpiar pendientes y cola. close/stop deben ser idempotentes.
   No basta un booleano: cerrar el socket desbloquea readObject.

## Distribución de clases a implementar

- backend/proyecto/server/Server: accept, clasificación Connect, registro de
  sesiones, join y distribución a otros usuarios.
- backend/proyecto/server/Worker: atención SYNC, sesión autenticada, permisos y
  métodos deliverReserva que escriben únicamente ASYNC después del COMMIT.
- frontend/proyecto/proxy/SocketTransport: implementa RpcTransport, administra
  ambos sockets y el sid, handshake, login/join y exchange SYNC.
- frontend/proyecto/proxy/SocketMonitor: único lector ASYNC; invoca listeners.
  La presentación ya hace invokeLater, no debe actualizar Swing desde la red.
- BackendApplication construye el servidor con ReservaService inyectable.
  ServiceProxy usa SocketTransport al terminar esta tarea; no cambiar los controllers.

exchange serializa TODO el ciclo enviar/leer en SYNC con un lock dedicado y verifica
requestId. close no toma ese lock: debe poder desbloquear una lectura pendiente.
Nunca ejecutar exchange en EDT. El monitor ASYNC no utiliza el lock SYNC.
Las escrituras ASYNC de cada Worker también se serializan y usan flush/reset.
Un cliente lento no bloquea broadcasts: cola de salida acotada por cliente con
escritor propio; si se satura, desconectar solo ese cliente. No emitir antes del commit.

Mantener timeouts acotados para connect, saludo, login/join y peticiones SYNC.
No aplicar al canal ASYNC un timeout corto de petición: puede estar ocioso sin error.
Rechazar tipos inesperados por canal; cerrar ante corrupción del protocolo.
ObjectInputFilter debe incluir los nuevos mensajes y restringir tamaños/profundidad.
No registrar sid ni claves; sid permite vincular el segundo canal. La red TCP sin TLS
es solo para laboratorio confiable, no Internet. Limitar sesiones sin login/ASYNC.

## Pruebas que debe agregar el compañero

JUnit/Failsafe con servidor en puerto efímero y ReservaService simulado (sin XML):

- handshake SYNC y login, join ASYNC con sid correcto;
- rechazo de sid desconocido, no autenticado, vencido y segundo join;
- dos clientes/usuarios: nueva reserva llega al otro, no al creador;
- respuesta SYNC y notificación ASYNC simultáneas sin interferencia;
- evento antes de registro del listener, orden y límite de la cola;
- dos exchange concurrentes no cruzan respuestas;
- cierre de cualquiera de los canales termina el otro y no deja hilos;
- versión incorrecta, tipo incorrecto, timeout y error de login/join;
- cliente ASYNC lento no bloquea operaciones ni otros clientes.

Estas pruebas todavía NO existen: las pruebas de esta base son de contratos
y serialización, no una prueba de los dos sockets funcionando.

## Cómo tomar esta base

Después de fusionar el PR base-dos-sockets a desarrollo, crear comunicacion-sockets
desde desarrollo actualizado. Si ya hay una rama propia, integrar origin/desarrollo
con merge y resolver conflictos sin sobrescribir trabajo. No crear otra interfaz
de negocio ni cambiar el esquema SQL por este ajuste de transporte.
