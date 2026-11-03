package proyecto.proxy;

import proyecto.protocol.ReservaCreada;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;


final class SocketMonitor implements Runnable, AutoCloseable {

    private static final int MAX_PENDIENTES = 100;

    private final Socket socket;
    private final ObjectInputStream in;
    private final Runnable alTerminar;
    private final AtomicBoolean cerrado = new AtomicBoolean(false);

    private final Object lock = new Object();
    private final List<Consumer<ReservaCreada>> listeners = new ArrayList<>();
    private final List<ReservaCreada> pendientes = new ArrayList<>();


    SocketMonitor(Socket socket, ObjectInputStream in, Runnable alTerminar) {
        this.socket = socket;
        this.in = in;
        this.alTerminar = alTerminar;
    }

    void start() {
        Thread hilo = new Thread(this, "socket-monitor");
        hilo.setDaemon(true);
        hilo.start();
    }

    @Override
    public void run() {
        try {
            while (!cerrado.get()) {
                Object recibido = in.readObject();
                if (!(recibido instanceof ReservaCreada evento)) return; // por ASYNC solo viajan alertas
                if (!entregar(evento)) return;
            }
        } catch (IOException | ClassNotFoundException e) {
            // el servidor cerro el canal, o mandó algo invalido
        } finally {
            close();
            alTerminar.run();
        }
    }

    private boolean entregar(ReservaCreada evento) {
        synchronized (lock) {
            if (listeners.isEmpty()) {
                if (pendientes.size() >= MAX_PENDIENTES) {
                    System.err.println("Demasiadas alertas sin nadie que las reciba: se cierra la sesión");
                    return false;
                }
                pendientes.add(evento);
                return true;
            }
            avisar(List.copyOf(listeners), evento);
            return true;
        }
    }

    void addReservaListener(Consumer<ReservaCreada> listener) {
        Objects.requireNonNull(listener);
        synchronized (lock) {
            if (listeners.contains(listener)) return;
            boolean eraElPrimero = listeners.isEmpty();
            listeners.add(listener);
            if (eraElPrimero && !pendientes.isEmpty()) {
                List<ReservaCreada> guardadas = new ArrayList<>(pendientes);
                pendientes.clear();
                for (ReservaCreada evento : guardadas) avisar(List.of(listener), evento); // en orden
            }
        }
    }

    void removeReservaListener(Consumer<ReservaCreada> listener) {
        synchronized (lock) {
            listeners.remove(listener);
        }
    }

    private static void avisar(List<Consumer<ReservaCreada>> destinos, ReservaCreada evento) {
        for (Consumer<ReservaCreada> listener : destinos) {
            try {
                listener.accept(evento);
            } catch (RuntimeException e) {
                System.err.println("Un listener de alertas falló: " + e); // no debe matar al monitor
            }
        }
    }

    @Override
    public void close() {
        if (!cerrado.compareAndSet(false, true)) return;
        try { socket.close(); } catch (IOException ignorado) { }
        synchronized (lock) {
            listeners.clear();
            pendientes.clear();
        }
    }
}