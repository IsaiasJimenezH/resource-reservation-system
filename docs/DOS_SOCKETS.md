# Comunicación con dos sockets

La aplicación sigue el esquema SYNC/ASYNC del profesor. Cada frontend abre dos
conexiones TCP al mismo puerto del backend y ambas forman una sola sesión mediante
un `sid` aleatorio generado por el servidor.

## Secuencia

1. `SocketTransport` abre SYNC y envía `Connect.sync()`.
2. El servidor crea un `Worker` y responde `Connected.accepted(sid)`.
3. El cliente envía `LOGIN` por SYNC.
4. Después del login abre ASYNC y envía `Connect.async(sid)`.
5. Las operaciones usan exclusivamente SYNC como pares `Request`/`Response`.
6. Las reservas creadas por otros usuarios llegan exclusivamente por ASYNC como
   `ReservaCreada` y `SocketMonitor` las entrega a los listeners.

`ServiceProxy` oculta el transporte a la presentación. El backend valida sesión y
rol en `RequestDispatcher`; solamente él accede a MySQL. Una notificación se emite
después de confirmar la transacción de la reserva.

## Concurrencia y cierre

- El intercambio SYNC se serializa por cliente y verifica el `requestId`.
- Cada `Worker` tiene una cola acotada de alertas y un escritor propio; un cliente
  lento no bloquea a los demás.
- Los eventos recibidos antes de registrar el primer listener se conservan en una
  cola acotada y se entregan en orden.
- Cerrar cualquiera de los canales invalida la sesión y cierra el otro.
- Los filtros de deserialización limitan tipos, profundidad y tamaños.
- Los timeouts cubren conexión, saludo, login y peticiones; ASYNC puede permanecer
  ocioso sin expirar.

Las pruebas `ServerIT`, `SocketTransportIT`, `SocketMonitorTest` y
`SocketMonitorConcurrenciaTest` verifican handshake, errores de protocolo,
concurrencia, alertas, saturación y cierres.
