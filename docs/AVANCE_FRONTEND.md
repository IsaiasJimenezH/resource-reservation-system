# Parte 3 - primer avance

Rama: frontend-alertas. Paquete nuevo: proyecto.presentation.alertas.

- Model: lista de sesión, eventos sin duplicados, descarte local y limpieza.
- Controller: recibe ReservaCreada desde cualquier hilo y actualiza en EDT;
  ignora reservas propias y eventos posteriores al cierre.
- View.form + View: tabla de actividad, iconos Ver/Descartar, detalle y confirmación.
- TableModel: mismo enfoque de las pantallas existentes, iconos reutilizados.
- PruebaAlertas: ventana manual SIN servidor, SIN MySQL, con botón para simular eventos.

En IntelliJ ejecutar PruebaAlertas.main con el módulo frontend y compilación de
formularios por IntelliJ (GUI Designer). Maven por sí solo no instrumenta .form.
La ventana tiene pestañas ficticias y el panel a la derecha para comprobar que
permanece visible. No representa una conexión real ni cambia datos persistidos.

Comprobar: estado vacío, simular evento, cambiar pestaña, ver detalle, responder
No al descarte (conserva fila), responder Sí (quita fila), cerrar la ventana.

Próximo avance: integrar el panel en Application, suscribir/desuscribir el mismo
Controller en ServiceProxy y cerrar la sesión correctamente. PendingTransport
todavía no permite suscripción; no simular éxito ni modificarlo desde esta rama.
Después adaptar las llamadas de las pantallas a SwingWorker y probar con sockets.
No se modifican backend, shared ni los formularios existentes en este primer paso.
