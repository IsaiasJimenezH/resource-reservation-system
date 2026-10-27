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

## Segundo avance: integración y ciclo de vida

Application compone las pestañas reales y el panel mediante MainPanel para ambos
roles. PruebaAlertas reutiliza esa misma composición. No se añade el botón de
simulación a la aplicación real ni se modifica el diseño de los formularios existentes.

Subscription registra el Controller en ServiceProxy; se registra antes de cargar
las pestañas. Al cerrar se limpia el modelo, se rechazan eventos tardíos y se retira
el listener. Application limpia Sesion y cierra el proxy fuera del EDT, también si
el login se cancela o falla la creación de la ventana. Un error al registrar las
alertas se informa: no se abre silenciosamente un sistema sin notificaciones.

PendingTransport sigue sin permitir login/suscripción. Esta integración no hace
funcionar la red antes del trabajo del compañero 2. Las pruebas usan transporte
simulado y no prueban MySQL ni sockets reales. Falta una prueba visual completa
con Application y un backend funcional.

## Material nuevo del profesor y coordinación

Personas-3 es el ejemplo asíncrono (contiene SocketMonitor y MVC de alertas).
Personas-4 contiene la variante síncrona. No inferir el orden por el sufijo de carpeta.
El PDF 14 y Personas-3 usan dos sockets SYNC/ASYNC enlazados por sid; el monitor
entrega eventos a un listener mediante SwingUtilities.invokeLater.

Nuestra presentación conserva MVC/listener/EDT y el panel fuera de tabs. El contrato
de transporte inicial del repositorio propone un solo canal con UUID: **no es una
copia literal del protocolo de clase**. Avisar al compañero 2 antes de continuar
la red y acordar si debe adaptarse al esquema de dos sockets del profesor. No cambiar
shared/proxy/servidor unilateralmente. addReservaListener puede ocultar cualquiera
de los dos diseños; esta integración visual no decide cuántos sockets se abren.

Próximo avance: mover las llamadas de las pantallas a SwingWorker y verificar
recepción real, cierre y errores junto con el compañero 2. No se modificó backend
ni shared. La revisión del PDF de grafos no es necesaria para esta tarea.
