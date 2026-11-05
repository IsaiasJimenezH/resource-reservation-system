package proyecto.proxy;

import proyecto.logic.ServiceException;
import proyecto.protocol.Connect;
import proyecto.protocol.Connected;
import proyecto.protocol.Operation;
import proyecto.protocol.Request;
import proyecto.protocol.ReservaCreada;
import proyecto.protocol.Response;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;


public final class SocketTransport implements RpcTransport {

    private static final int PUERTO_POR_DEFECTO = 5050;
    private static final int TIMEOUT_CONEXION_MS = 5_000;
    private static final int TIMEOUT_PETICION_MS = 60_000;

    private final String host;
    private final int puerto;
    private final int timeoutConexionMs;
    private final int timeoutPeticionMs;

    private final Object lockSync = new Object();
    private final Object lockEstado = new Object();
    private final AtomicBoolean cerrado = new AtomicBoolean(false);
    private Conexion actual;

    public SocketTransport(String host, int puerto, int timeoutConexionMs, int timeoutPeticionMs) {
        this.host = Objects.requireNonNull(host);
        if (puerto < 1 || puerto > 65535) throw new IllegalArgumentException("Puerto inválido");
        if (timeoutConexionMs < 1 || timeoutPeticionMs < 1) throw new IllegalArgumentException("Timeout inválido");
        this.puerto = puerto;
        this.timeoutConexionMs = timeoutConexionMs;
        this.timeoutPeticionMs = timeoutPeticionMs;
    }

    public static SocketTransport desdePropiedades() {
        return new SocketTransport(
                System.getProperty("backend.host", "127.0.0.1"),
                Integer.getInteger("backend.port", PUERTO_POR_DEFECTO),
                Integer.getInteger("backend.connectTimeout", TIMEOUT_CONEXION_MS),
                Integer.getInteger("backend.timeout", TIMEOUT_PETICION_MS));
    }


    @Override
    public Response exchange(Request request) {
        Objects.requireNonNull(request);
        synchronized (lockSync) {
            if (cerrado.get()) return fallo(request, "NETWORK", "La conexión está cerrada");
            if (request.operation() == Operation.LOGIN) return iniciarSesion(request);
            Conexion conexion = conexionActual();
            if (conexion == null) {
                return fallo(request, "NETWORK", "No hay conexión con el servidor. Inicie sesión de nuevo.");
            }
            return enviarYRecibir(conexion, request);
        }
    }

    /** Un LOGIN siempre empieza una sesión nueva: conecta SYNC, hace login y luego une ASYNC. */
    private Response iniciarSesion(Request login) {
        cerrarConexion(null);
        Conexion conexion = new Conexion();
        try {
            publicar(conexion);
            abrirSync(conexion);
            Response respuesta = enviarYRecibir(conexion, login);
            if (respuesta.error() != null) {
                cerrarConexion(conexion);
                return respuesta;
            }
            unirAsync(conexion);
            return respuesta;
        } catch (SocketTimeoutException e) {
            cerrarConexion(conexion);
            return fallo(login, "TIMEOUT", "El servidor no respondió a tiempo");
        } catch (IOException | ClassNotFoundException e) {
            cerrarConexion(conexion);
            return fallo(login, "NETWORK", "No se pudo conectar con el servidor (" + host + ":" + puerto + ")");
        }
    }

    private Response enviarYRecibir(Conexion conexion, Request request) {
        try {
            conexion.out.reset();
            conexion.out.writeObject(request);
            conexion.out.flush();
            Object recibido = conexion.in.readObject();
            if (recibido instanceof Response respuesta && respuesta.requestId().equals(request.id())) {
                return respuesta;
            }
            cerrarConexion(conexion);
            return fallo(request, "PROTOCOL_ERROR", "El servidor respondió algo inesperado");
        } catch (SocketTimeoutException e) {
            cerrarConexion(conexion);
            return fallo(request, "TIMEOUT", "El servidor no respondió a tiempo. La operación pudo haberse "
                    + "realizado: verifique antes de repetirla. Vuelva a iniciar sesión.");
        } catch (IOException | ClassNotFoundException e) {
            cerrarConexion(conexion);
            return fallo(request, "NETWORK", cerrado.get()
                    ? "La conexión está cerrada"
                    : "Se perdió la conexión con el servidor. Inicie sesión de nuevo.");
        }
    }


    private void abrirSync(Conexion conexion) throws IOException, ClassNotFoundException {
        Socket socket = new Socket();
        conexion.ponerSync(socket);
        socket.connect(new InetSocketAddress(host, puerto), timeoutConexionMs);
        socket.setTcpNoDelay(true);
        socket.setSoTimeout(timeoutConexionMs);


        conexion.out = new ObjectOutputStream(socket.getOutputStream());
        conexion.out.flush();
        conexion.in = new ObjectInputStream(socket.getInputStream());
        ProtocolFilter.apply(conexion.in);

        conexion.out.writeObject(Connect.sync());
        conexion.out.flush();
        Object respuesta = conexion.in.readObject();
        if (!(respuesta instanceof Connected conectado) || conectado.error() != null) {
            throw new IOException("El servidor rechazó la conexión");
        }
        conexion.sid = conectado.sid();
        socket.setSoTimeout(timeoutPeticionMs);
    }

    private void unirAsync(Conexion conexion) throws IOException, ClassNotFoundException {
        Socket socket = new Socket();
        conexion.ponerAsync(socket);
        socket.connect(new InetSocketAddress(host, puerto), timeoutConexionMs);
        socket.setTcpNoDelay(true);
        socket.setSoTimeout(timeoutConexionMs);

        ObjectOutputStream out = new ObjectOutputStream(socket.getOutputStream());
        out.flush();
        ObjectInputStream in = new ObjectInputStream(socket.getInputStream());
        ProtocolFilter.apply(in);

        out.writeObject(Connect.async(conexion.sid));
        out.flush();
        Object respuesta = in.readObject();
        if (!(respuesta instanceof Connected conectado) || conectado.error() != null || !conexion.sid.equals(conectado.sid())) {
            throw new IOException("El servidor rechazó el canal de alertas");
        }
        socket.setSoTimeout(0);

        SocketMonitor monitor = new SocketMonitor(socket, in, () -> cerrarConexion(conexion));
        conexion.ponerMonitor(monitor);
        monitor.start();
    }


    @Override
    public void addReservaListener(Consumer<ReservaCreada> listener) {
        SocketMonitor monitor = monitorActual();
        if (monitor == null) {
            throw new ServiceException("AUTH", "Debe iniciar sesión antes de recibir alertas");
        }
        monitor.addReservaListener(listener);
    }

    @Override
    public void removeReservaListener(Consumer<ReservaCreada> listener) {
        SocketMonitor monitor = monitorActual();
        if (monitor != null) monitor.removeReservaListener(listener);
    }

    @Override
    public void close() {
        if (!cerrado.compareAndSet(false, true)) return;
        cerrarConexion(null);
    }

    private void publicar(Conexion conexion) throws IOException {
        synchronized (lockEstado) {
            if (cerrado.get()) throw new IOException("Transporte cerrado");
            actual = conexion;
        }
    }

    private Conexion conexionActual() {
        synchronized (lockEstado) {
            return actual;
        }
    }

    private SocketMonitor monitorActual() {
        Conexion conexion = conexionActual();
        return conexion == null ? null : conexion.monitor();
    }

    private void cerrarConexion(Conexion dada) {
        Conexion aCerrar;
        synchronized (lockEstado) {
            aCerrar = dada == null ? actual : dada;
            if (aCerrar == actual) actual = null;
        }
        if (aCerrar != null) aCerrar.cerrar();
    }

    private static Response fallo(Request request, String codigo, String mensaje) {
        return Response.failure(request.id(), codigo, mensaje);
    }

    private static final class Conexion {
        private Socket sync;
        private Socket async;
        private SocketMonitor monitor;
        private boolean cerrada;
        ObjectOutputStream out;
        ObjectInputStream in;
        String sid;

        synchronized void ponerSync(Socket socket) throws IOException {
            if (cerrada) { cerrarSocket(socket); throw new IOException("Conexión cerrada"); }
            sync = socket;
        }

        synchronized void ponerAsync(Socket socket) throws IOException {
            if (cerrada) { cerrarSocket(socket); throw new IOException("Conexión cerrada"); }
            async = socket;
        }

        synchronized void ponerMonitor(SocketMonitor nuevo) throws IOException {
            if (cerrada) { nuevo.close(); throw new IOException("Conexión cerrada"); }
            monitor = nuevo;
        }

        synchronized SocketMonitor monitor() {
            return monitor;
        }

        synchronized void cerrar() {
            if (cerrada) return;
            cerrada = true;
            if (monitor != null) monitor.close();
            cerrarSocket(async);
            cerrarSocket(sync);
        }

        private static void cerrarSocket(Socket socket) {
            if (socket == null) return;
            try { socket.close(); } catch (IOException ignorado) { }
        }
    }
}