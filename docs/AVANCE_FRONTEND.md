# Frontend y alertas - estado final

La rama `frontend-alertas` implementa la presentación distribuida sobre
`ReservaService`; ningún controlador conoce sockets ni MySQL.

## Integración

- `Application` crea un único `ServiceProxy` para login y la sesión principal.
- `ServiceProxy` usa `SocketTransport`, que abre los canales SYNC y ASYNC.
- `Subscription` registra el controlador de alertas después del login y lo retira
  al cerrar la ventana.
- `MainPanel` coloca las alertas al este de las pestañas para ambos roles, por lo
  que permanecen visibles al cambiar de pantalla.
- El cierre limpia la sesión y desconecta ambos sockets fuera del EDT.

## Alertas

- El backend envía `ReservaCreada` únicamente a los demás usuarios conectados.
- `SocketMonitor` recibe eventos en el canal ASYNC y los entrega en orden.
- El controlador publica el evento en el EDT, ignora reservas propias y duplicados.
- Ver abre el detalle de la reserva en una ventana emergente.
- Descartar pide confirmación y elimina solo el elemento local; no cancela la reserva
  ni realiza una llamada al backend.
- La lista se limita a la sesión activa y se limpia al cerrar.

## Trabajo en segundo plano

Login, cambio de clave, reservas, funcionarios, categorías, recursos,
calendarización, actividades, estadísticas y reportes usan `SwingWorker`. Los
controles se desactivan durante cada operación, se rechazan solicitudes duplicadas
y los modelos de Swing se actualizan únicamente en el EDT.

## Verificación

Las pruebas de presentación comprueban el modelo, descarte local, ciclo de vida,
EDT y ubicación fuera de las pestañas. Las pruebas de sockets comprueban handshake,
peticiones concurrentes, cierres y recepción de eventos. `ServerIT` comprueba que
la reserva llega a los otros usuarios, nunca al creador, y que un cliente lento no
bloquea al resto.

La prueba manual final requiere MySQL activo, `database.properties`, un backend y
dos frontend autenticados con usuarios distintos.
