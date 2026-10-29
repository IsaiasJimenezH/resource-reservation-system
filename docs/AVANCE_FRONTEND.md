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

Nuestra presentación conserva MVC/listener/EDT y el panel fuera de tabs. La base
integrada desde desarrollo ya define dos sockets SYNC/ASYNC enlazados por sid,
con protocolo versión 2. Ver DOS_SOCKETS.md. La implementación real del transporte
continúa pendiente del compañero 2; no se debe confundir el contrato con red funcional.

Próximo avance: mover las llamadas de las pantallas a SwingWorker y verificar
recepción real, cierre y errores junto con el compañero 2. No se modificó backend
ni shared. La revisión del PDF de grafos no es necesaria para esta tarea.

## Tercer avance: ingreso sin bloquear Swing

El login usa SwingWorker: captura los campos en el EDT, invoca ReservaService
en segundo plano y actualiza modelo, sesión y vista en done(), en el EDT.
Mientras espera desactiva ingresar, cambiar clave y los campos; cancelar y cerrar
siguen disponibles. No admite solicitudes duplicadas ni autentica respuestas
tardías tras cancelar. Application conserva la responsabilidad de cerrar el proxy;
cancelar un worker por sí solo no garantiza interrumpir una lectura de socket.

Se conserva View.form. LoginView permite probar sin instrumentar formularios.
Las pruebas cubren ingreso en segundo plano, duplicados, error y cancelación.
Todavía falta comprobar visualmente Application en IntelliJ con transporte real.
Las cargas de las otras pantallas siguen pendientes. No se modificaron backend,
shared ni el transporte.

## Cuarto avance: cambio de contraseña asíncrono

El cambio valida ID, clave actual, nueva y confirmación antes de llamar al servicio.
Autenticación y cambio corren en SwingWorker; mientras tanto se bloquean nuevas
solicitudes, pero se permite cancelar. Si termina bien, se abre el sistema con el
usuario autenticado, sin repetir LOGIN en la misma conexión.

Si falla la autenticación se permite corregir los datos. Si falla el cambio después
de autenticar, se informa y se cierra el diálogo sin sesión; Application cierra el
proxy. Si se perdió la respuesta, no puede garantizarse que el servidor no aplicó
el cambio. Cancelar tampoco revierte una escritura ya enviada. Una cancelación
antes de enviar changePassword evita enviarla y ninguna respuesta tardía inicia sesión.

Pruebas automatizadas con servicio simulado: éxito con un solo LOGIN, validación
local, error posterior a autenticación y cancelación durante autenticación.
Pendiente prueba visual en IntelliJ y prueba con servidor real; View.form intacto.

## Quinto avance: carga de Actividades

La carga inicial y el botón Cargar consultan actividadesSemana mediante SwingWorker.
Fecha y lista se publican en el EDT únicamente después de una respuesta correcta;
un error conserva los datos anteriores. Durante la consulta se desactivan fecha,
Cargar e Imprimir y se rechazan cargas duplicadas. Si la sesión cambia o se cierra,
la respuesta no modifica la vista. Se conserva View.form.

Dos pruebas nuevas verifican consulta fuera del EDT, publicación en el EDT,
duplicados y conservación del modelo ante errores. Falta la prueba visual con red.
Esto no completa todas las pantallas: los demás controladores siguen pendientes,
y la generación/apertura del PDF se adapta en el avance siguiente.

## Sexto avance: reporte de Actividades sin bloquear Swing

Imprimir captura la fecha y una copia de la lista visible antes de iniciar un
SwingWorker. Generar y abrir el PDF se ejecuta fuera del EDT; controles y mensajes
se actualizan en el EDT. Mientras procesa no permite otra impresión ni recarga.
Si cambia o se cierra la sesión no muestra mensajes tardíos. El trabajo de archivo
ya iniciado puede finalizar incluso después del cierre (no se promete cancelación).

Dos pruebas nuevas usan un generador simulado para verificar ejecución fuera del
EDT, exclusión de duplicados, éxito y recuperación de controles ante errores.
No abren un visor real. Se conservan el formato, la ruta del reporte y View.form.

## Séptimo avance: consultas de Calendarización

Las categorías iniciales y las consultas de recursos/matriz corren en SwingWorker.
Los controles se desactivan durante la consulta, se evitan cargas duplicadas y
los resultados se publican en el EDT. Una respuesta de una sesión cerrada se ignora.
Si fallan las categorías, Cargar permite reintentarlas; después se eligen los filtros
y se pulsa Cargar para consultar la matriz. Un error conserva la tabla anterior.

El reporte usa fecha/categoría de la última consulta exitosa, no filtros cambiados
sin recargar. Su generación continúa síncrona y es el siguiente paso pendiente.
Dos pruebas verifican consultas fuera del EDT, actualización en el EDT, duplicados
y reintento de categorías. Falta validación visual y con transporte real.

## Octavo avance: PDF de Calendarización asíncrono

Generar y abrir el reporte ahora corre fuera del EDT. Se capturan la fecha,
categoría y listas de la última carga correcta; cambiar filtros sin recargar no
altera el contenido del reporte. Mientras procesa se bloquean nuevas impresiones
y cargas; éxito y error reactivan los controles en el EDT. Un cambio de sesión
impide mensajes tardíos, aunque el trabajo de archivo ya iniciado puede terminar.

Dos pruebas nuevas con generador simulado cubren éxito, error, duplicados y filtros
distintos a los de la tabla. No abren un visor real. El formato del PDF y el .form
no cambian. Pendiente revisión visual en IntelliJ y pruebas de integración.

## Estado de la adaptación de pantallas

Estadísticas, Reservas, Categorías, Funcionarios y Recursos también ejecutan sus
consultas, escrituras y reportes mediante SwingWorker. Cada pantalla captura los
campos antes de iniciar la tarea, bloquea operaciones duplicadas y publica cambios
del modelo en el EDT. En escrituras cuya respuesta pueda perderse se pide consultar
los datos antes de repetir, para evitar duplicar una operación ya aplicada.

Una prueba de arquitectura enumera todas las pantallas que usan ReservaService y
exige que declaren trabajo en segundo plano; también rechaza el patrón de publicar
directamente en el modelo una consulta al servicio. Es una protección estructural,
no reemplaza las pruebas funcionales ni las pruebas reales con sockets y MySQL.

Primera adaptación completa. Pendientes: pruebas específicas de los controladores
CRUD recientes, revisión visual de cada formulario, visor de PDF real y prueba de
integración con dos clientes, alertas, servidor y persistencia MySQL.
