package proyecto.proxy;

import proyecto.logic.Funcionario;
import proyecto.protocol.Channel;
import proyecto.protocol.Connect;
import proyecto.protocol.Connected;
import proyecto.protocol.Operation;
import proyecto.protocol.Request;
import proyecto.protocol.ReservaCreada;
import proyecto.protocol.Response;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Un servidor de mentira para probar el SocketTransport sin el backend real.
 * Habla el protocolo (saludo SYNC/ASYNC, login, respuestas, alertas) y permite provocar fallos:
 * respuestas lentas, conexiones que se cortan, respuestas incorrectas, etc.
 */
final class ServidorFalso implements AutoCloseable {

    /** Decide qué contestar a una petición (que no sea LOGIN). Si devuelve null, corta la conexión. */
    @FunctionalInterface
    interface Manejador {
        Object responder(Request peticion) throws Exception;
    }

    private static final class Sesion {
        final Socket sync;
        volatile Socket async;
        volatile ObjectOutputStream asyncOut;

        Sesion(Socket sync) {
            this.sync = sync;
        }
    }

    private final ServerSocket serverSocket;
    private final Map<String, Sesion> sesiones = new ConcurrentHashMap<>();
    private final AtomicInteger saludosSync = new AtomicInteger();
    private volatile Manejador manejador = peticion -> Response.success(peticion.id(), null);
    private volatile boolean rechazarSaludo;
    private volatile boolean rechazarAlertas;

    private ServidorFalso() throws IOException {
        serverSocket = new ServerSocket(0);
        Thread aceptador = new Thread(this::aceptar, "servidor-falso");
        aceptador.setDaemon(true);
        aceptador.start();
    }

    static ServidorFalso iniciar() throws IOException {
        return new ServidorFalso();
    }

    int puerto() {
        return serverSocket.getLocalPort();
    }

    /** Qué contestar a las peticiones que no son LOGIN (por defecto: éxito sin resultado). */
    void respondiendo(Manejador nuevo) {
        this.manejador = nuevo;
    }

    void rechazarElSaludo(boolean rechazar) {
        this.rechazarSaludo = rechazar;
    }

    void rechazarElCanalDeAlertas(boolean rechazar) {
        this.rechazarAlertas = rechazar;
    }

    /** Cuántos saludos SYNC aceptó en total (una por cada sesión que se abrió). */
    int saludosSyncRecibidos() {
        return saludosSync.get();
    }

    /** Cuántas sesiones tienen la conexión de preguntas abierta ahora mismo. */
    int sesionesActivas() {
        return sesiones.size();
    }

    /** Cuántas sesiones tienen unido su canal de alertas. */
    int sesionesConAlertas() {
        int cuantas = 0;
        for (Sesion sesion : sesiones.values()) {
            if (sesion.asyncOut != null) cuantas++;
        }
        return cuantas;
    }

    void enviarAlertaATodos(ReservaCreada alerta) {
        for (Sesion sesion : sesiones.values()) {
            ObjectOutputStream salida = sesion.asyncOut;
            if (salida == null) continue;
            try {
                escribir(salida, alerta);
            } catch (IOException ignorado) {
                // esa sesión ya se había ido
            }
        }
    }

    /** Cierra solo el canal de alertas de todas las sesiones (el de preguntas queda abierto). */
    void cerrarCanalesDeAlertas() {
        for (Sesion sesion : sesiones.values()) {
            cerrar(sesion.async);
        }
    }

    // ------------------------------------------------------------------

    private void aceptar() {
        while (!serverSocket.isClosed()) {
            try {
                Socket socket = serverSocket.accept();
                Thread hilo = new Thread(() -> atender(socket), "servidor-falso-conexion");
                hilo.setDaemon(true);
                hilo.start();
            } catch (IOException cerrado) {
                return;
            }
        }
    }

    private void atender(Socket socket) {
        try {
            socket.setTcpNoDelay(true);
            ObjectOutputStream salida = new ObjectOutputStream(socket.getOutputStream());
            salida.flush();
            ObjectInputStream entrada = new ObjectInputStream(socket.getInputStream());
            ProtocolFilter.apply(entrada);
            Connect saludo = (Connect) entrada.readObject();
            if (saludo.channel() == Channel.SYNC) {
                atenderPreguntas(socket, salida, entrada);
            } else {
                unirAlertas(saludo.sid(), socket, salida);
            }
        } catch (IOException | ClassNotFoundException | RuntimeException terminada) {
            cerrar(socket);
        }
    }

    private void atenderPreguntas(Socket socket, ObjectOutputStream salida, ObjectInputStream entrada)
            throws IOException {
        if (rechazarSaludo) {
            escribir(salida, Connected.rejected("AUTH", "Saludo rechazado"));
            cerrar(socket);
            return;
        }
        String sid = UUID.randomUUID().toString();
        Sesion sesion = new Sesion(socket);
        sesiones.put(sid, sesion);
        saludosSync.incrementAndGet();
        try {
            escribir(salida, Connected.accepted(sid));
            while (true) {
                Request peticion = (Request) entrada.readObject();
                Object respuesta = peticion.operation() == Operation.LOGIN ? login(peticion) : manejador.responder(peticion);
                if (respuesta == null) return;   // cortar la conexión a propósito
                escribir(salida, respuesta);
            }
        } catch (Exception terminada) {
            // el cliente se fue, o se cortó a propósito
        } finally {
            sesiones.remove(sid);
            cerrar(socket);
            cerrar(sesion.async);
        }
    }

    private void unirAlertas(String sid, Socket socket, ObjectOutputStream salida) throws IOException {
        Sesion sesion = sesiones.get(sid);
        if (sesion == null || rechazarAlertas || sesion.async != null) {
            escribir(salida, Connected.rejected("AUTH", "Canal de alertas rechazado"));
            cerrar(socket);
            return;
        }
        synchronized (salida) {   // así ninguna alerta se escribe antes de la confirmación
            sesion.async = socket;
            sesion.asyncOut = salida;
            escribir(salida, Connected.accepted(sid));
        }
    }

    private static Response login(Request peticion) {
        String id = (String) peticion.arguments()[0];
        String clave = (String) peticion.arguments()[1];
        if ("ok".equals(clave)) return Response.success(peticion.id(), new Funcionario(id, id, "1111"));
        return Response.failure(peticion.id(), "AUTH", "ID o clave incorrectos");
    }

    private static void escribir(ObjectOutputStream salida, Object objeto) throws IOException {
        synchronized (salida) {
            salida.reset();
            salida.writeObject(objeto);
            salida.flush();
        }
    }

    private static void cerrar(Socket socket) {
        if (socket == null) return;
        try { socket.close(); } catch (IOException ignorado) { }
    }

    @Override
    public void close() {
        try { serverSocket.close(); } catch (IOException ignorado) { }
        for (Sesion sesion : sesiones.values()) {
            cerrar(sesion.sync);
            cerrar(sesion.async);
        }
    }
}