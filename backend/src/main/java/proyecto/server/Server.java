package proyecto.server;

import proyecto.logic.Reserva;
import proyecto.logic.ReservaService;
import proyecto.logic.Usuario;
import proyecto.protocol.Channel;
import proyecto.protocol.Connect;
import proyecto.protocol.Connected;
import proyecto.protocol.ReservaCreada;

import java.util.concurrent.Semaphore;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;


public final class Server implements AutoCloseable {

    private static final int MAX_SESIONES = 200;
    private static final int MAX_SALUDOS_A_LA_VEZ = 50;
    private static final int SEGUNDOS_SALUDO = 10;

    private final ServerSocket serverSocket;
    private final RequestDispatcher dispatcher;

    private final Map<String, Worker> sesiones = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();
    private final AtomicInteger enSaludo = new AtomicInteger();
    private final Semaphore cuposSesiones = new Semaphore(MAX_SESIONES);
    private final AtomicBoolean cerrado = new AtomicBoolean(false);


    public Server(int puerto, ReservaService service) throws IOException {
        this.serverSocket = new ServerSocket(puerto);
        this.dispatcher = new RequestDispatcher(service, this::difundir);
    }

    public int getPort() {
        return serverSocket.getLocalPort();
    }

    public void start() {
        Thread aceptador = new Thread(this::aceptarConexiones, "server-accept");
        aceptador.start();
    }

    private void aceptarConexiones() {
        while (!cerrado.get()) {
            try {
                Socket socket = serverSocket.accept();

                if (enSaludo.incrementAndGet() > MAX_SALUDOS_A_LA_VEZ) {
                    enSaludo.decrementAndGet();
                    cerrarSocket(socket);
                    continue;
                }

                Thread saludo = new Thread(
                        () -> saludar(socket),
                        "server-saludo"
                );

                saludo.setDaemon(true);
                saludo.start();

            } catch (IOException e) {
                if (cerrado.get()) return;

                System.err.println(
                        "Error aceptando una conexión: " + e.getMessage()
                );
                pausa();
            }
        }
    }

    private void saludar(Socket socket) {
        boolean entregado = false;
        try {
            socket.setTcpNoDelay(true);
            socket.setSoTimeout(SEGUNDOS_SALUDO * 1000);

            ObjectOutputStream out = new ObjectOutputStream(socket.getOutputStream());
            out.flush();
            ObjectInputStream in = new ObjectInputStream(socket.getInputStream());
            ProtocolFilter.apply(in);

            Object primero = in.readObject();
            if (!(primero instanceof Connect connect)) return;

            entregado = connect.channel() == Channel.SYNC
                    ? abrirSesion(socket, out, in)
                    : unirAsync(connect, socket, out, in);
        } catch (IOException | ClassNotFoundException e) {
            //obligado
        } finally {
            enSaludo.decrementAndGet();
            if (!entregado) cerrarSocket(socket);
        }
    }


    private boolean abrirSesion(
            Socket socket,
            ObjectOutputStream out,
            ObjectInputStream in
    ) {
        if (!cuposSesiones.tryAcquire()) {
            return false;
        }

        String sid = nuevoSid();

        Worker worker = new Worker(
                sid,
                socket,
                out,
                in,
                dispatcher,
                this::sesionCerrada
        );

        sesiones.put(sid, worker);

        try {
            out.writeObject(Connected.accepted(sid));
            out.flush();

        } catch (IOException e) {
            if (sesiones.remove(sid, worker)) {
                cuposSesiones.release();
            }
            return false;
        }

        Thread hilo = new Thread(worker, "server-worker");
        hilo.setDaemon(true);
        hilo.start();

        return true;
    }


    private boolean unirAsync(Connect connect, Socket socket, ObjectOutputStream out, ObjectInputStream in) {
        Worker worker = sesiones.get(connect.sid());
        if (worker != null && worker.attachAsync(socket, out, in)) return true;
        try {
            out.writeObject(Connected.rejected("AUTH", "No se pudo vincular el canal de alertas"));
            out.flush();
        } catch (IOException ignorado) { }
        return false;
    }

    private String nuevoSid() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }


    private void sesionCerrada(Worker worker) {
        if (sesiones.remove(worker.getSid(), worker)) {
            cuposSesiones.release();
        }
    }



    private void difundir(Usuario creador, Reserva reserva) {
        ReservaCreada evento = new ReservaCreada(UUID.randomUUID(), reserva);
        for (Worker worker : sesiones.values()) {
            Usuario destino = worker.getUsuario();
            if (destino != null && !destino.getId().equals(creador.getId())) {
                worker.deliverReserva(evento); // no bloquea
            }
        }
    }

    @Override
    public void close() {
        if (!cerrado.compareAndSet(false, true)) return;
        cerrarServerSocket();
        for (Worker worker : new ArrayList<>(sesiones.values())) {
            worker.cerrar();
        }
    }

    private void cerrarServerSocket() {
        try { serverSocket.close(); } catch (IOException ignorado) { }
    }

    private static void cerrarSocket(Socket socket) {
        try { socket.close(); } catch (IOException ignorado) { }
    }

    private static void pausa() {
        try { Thread.sleep(100); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}