package proyecto.server;

import proyecto.logic.Usuario;
import proyecto.protocol.Connected;
import proyecto.protocol.Operation;
import proyecto.protocol.Request;
import proyecto.protocol.ReservaCreada;
import proyecto.protocol.Response;

import java.io.EOFException;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;
import java.net.SocketException;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Atiende a UN cliente conectado (una sesión).
 * - Canal SYNC: este hilo lee Requests y responde Responses.
 * - Canal ASYNC: otro hilo escribe las alertas (ReservaCreada) que le mandan los demás.
 */
public final class Worker implements Runnable {

    private static final int MAX_INTENTOS_LOGIN = 5;
    private static final int COLA_ALERTAS = 100;
    private static final int SEGUNDOS_ESPERA_LOGIN = 30;  // sin login, no dejamos conexiones colgadas
    private static final int SEGUNDOS_ESPERA_ASYNC = 10;  // tiempo para abrir el segundo socket tras el login

    /** Un solo hilo "vigilante" para todos los Workers. */
    private static final ScheduledExecutorService VIGILANTE =
            Executors.newSingleThreadScheduledExecutor(tarea -> {
                Thread hilo = new Thread(tarea, "vigilante-async");
                hilo.setDaemon(true);
                return hilo;
            });

    private final String sid;
    private final Socket syncSocket;
    private final ObjectOutputStream syncOut;
    private final ObjectInputStream syncIn;
    private final RequestDispatcher dispatcher;
    private final Consumer<Worker> alCerrar;

    private volatile Usuario usuario;          // null hasta que haga login
    private volatile boolean asyncListo;       // true cuando el segundo socket quedó vinculado
    private final AtomicBoolean cerrado = new AtomicBoolean(false);

    private final Object lockAsync = new Object();
    private volatile Socket asyncSocket;
    private ObjectOutputStream asyncOut;
    private ObjectInputStream asyncIn;
    private Thread escritor;
    private final BlockingQueue<ReservaCreada> alertas = new ArrayBlockingQueue<>(COLA_ALERTAS);

    public Worker(String sid, Socket syncSocket, ObjectOutputStream syncOut, ObjectInputStream syncIn,
                  RequestDispatcher dispatcher, Consumer<Worker> alCerrar) {
        this.sid = sid;
        this.syncSocket = syncSocket;
        this.syncOut = syncOut;
        this.syncIn = syncIn;
        this.dispatcher = dispatcher;
        this.alCerrar = alCerrar;
    }

    public String getSid() { return sid; }

    /** Usuario autenticado de esta sesión (null si aún no hizo login). */
    public Usuario getUsuario() { return usuario; }

    // ------------------------------------------------------------------
    // Canal SYNC: pregunta -> respuesta
    // ------------------------------------------------------------------

    @Override
    public void run() {
        try {
            syncSocket.setSoTimeout(SEGUNDOS_ESPERA_LOGIN * 1000);
            int fallosLogin = 0;

            while (!cerrado.get()) {
                Object recibido = syncIn.readObject();
                if (!(recibido instanceof Request peticion)) {
                    return; // por SYNC solo se aceptan Request: lo demás es error de protocolo
                }
                boolean esLogin = peticion.operation() == Operation.LOGIN;

                Response respuesta;
                if (!esLogin && usuario != null && !asyncListo) {
                    respuesta = Response.failure(peticion.id(), "AUTH", "La sesión aún no está completa");
                } else {
                    respuesta = dispatcher.handle(usuario, peticion);
                }

                boolean cerrarDespues = false;
                if (esLogin) {
                    if (respuesta.error() == null && !(respuesta.result() instanceof Usuario)) {
                        respuesta = Response.failure(peticion.id(), "AUTH", "Credenciales inválidas");
                    }
                    if (respuesta.error() == null) {
                        usuario = (Usuario) respuesta.result();
                        syncSocket.setSoTimeout(0); // ya hay login: el usuario puede tardar en actuar
                        VIGILANTE.schedule(() -> { if (!asyncListo) cerrar(); },
                                SEGUNDOS_ESPERA_ASYNC, TimeUnit.SECONDS);
                    } else if (usuario != null || ++fallosLogin >= MAX_INTENTOS_LOGIN) {
                        cerrarDespues = true; // segundo login o demasiados intentos fallidos
                    }
                }

                enviar(respuesta);
                if (cerrarDespues) return;
            }
        } catch (IOException | ClassNotFoundException e) {
            if (!(e instanceof EOFException) && !(e instanceof SocketException) && !cerrado.get())
                System.err.println("Sesión cerrada por: " + e.getClass().getSimpleName());
        } finally {
            cerrar();
        }
    }

    private void enviar(Response respuesta) throws IOException {
        syncOut.reset();
        syncOut.writeObject(respuesta);
        syncOut.flush();
    }

    // ------------------------------------------------------------------
    // Canal ASYNC: alertas hacia el cliente
    // ------------------------------------------------------------------

    /**
     * Lo llama el Server cuando llega el segundo socket con el sid de esta sesión.
     * @return true si quedó vinculado; false si se rechaza (la sesión actual NO se toca).
     */
    public boolean attachAsync(Socket socket, ObjectOutputStream out, ObjectInputStream in) {
        synchronized (lockAsync) {
            if (cerrado.get() || usuario == null || asyncSocket != null) return false;
            asyncSocket = socket;
            asyncOut = out;
            asyncIn = in;
            asyncListo = true;
            try {
                socket.setSoTimeout(0); // este canal puede pasar mucho rato sin tráfico
                out.reset();
                out.writeObject(Connected.accepted(sid)); // primero confirmar...
                out.flush();
            } catch (IOException e) {
                cerrar();
                return false;
            }
            asyncListo = true;                            // ...y solo después permitir alertas
            escritor = new Thread(this::escribirAlertas, "alertas-escritor");
            escritor.setDaemon(true);
            escritor.start();
            Thread vigilante = new Thread(this::vigilarAsync, "alertas-vigilante");
            vigilante.setDaemon(true);
            vigilante.start();
            return true;
        }
    }

    /** Lo llama el Server para mandarle una alerta a este usuario. No bloquea. */
    public void deliverReserva(ReservaCreada evento) {
        if (!asyncListo || cerrado.get()) return;
        if (!alertas.offer(evento)) {
            System.err.println("Un cliente no recibe sus alertas a tiempo: se cierra su sesión");
            cerrar();
        }
    }

    private void escribirAlertas() {
        try {
            while (!cerrado.get()) {
                ReservaCreada evento = alertas.take();
                asyncOut.reset();
                asyncOut.writeObject(evento);
                asyncOut.flush();
            }
        } catch (InterruptedException | IOException e) {
            // la sesión se está cerrando
        } finally {
            cerrar();
        }
    }

    /** El cliente no debe escribir nada por ASYNC: si el canal se cierra (o escribe algo), se acaba la sesión. */
    private void vigilarAsync() {
        try {
            asyncIn.readObject();
        } catch (Exception e) {
            // cliente desconectado
        } finally {
            cerrar();
        }
    }

    // ------------------------------------------------------------------
    // Cierre (se puede llamar varias veces sin problema)
    // ------------------------------------------------------------------

    public void cerrar() {
        if (!cerrado.compareAndSet(false, true)) return;
        synchronized (lockAsync) {
            cerrarSocket(asyncSocket);
            if (escritor != null) escritor.interrupt();
        }
        cerrarSocket(syncSocket);
        alertas.clear();
        alCerrar.accept(this);
    }

    private static void cerrarSocket(Socket socket) {
        if (socket == null) return;
        try { socket.close(); } catch (IOException ignorado) { }
    }
}