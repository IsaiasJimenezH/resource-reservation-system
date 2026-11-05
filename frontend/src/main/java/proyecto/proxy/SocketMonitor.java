
package proyecto.proxy;

import proyecto.protocol.ReservaCreada;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

final class SocketMonitor implements Runnable, AutoCloseable {

    private static final int MAX_PENDIENTES = 100;

    private final Socket socket;
    private final ObjectInputStream in;
    private final Runnable alTerminar;

    private final AtomicBoolean cerrado = new AtomicBoolean(false);

    private final Object lock = new Object();

    private final List<Consumer<ReservaCreada>> listeners =
            new ArrayList<>();

    private final List<ReservaCreada> pendientes =
            new ArrayList<>();

    // Un solo hilo entrega las alertas en orden
    private final ThreadPoolExecutor entregador =
            new ThreadPoolExecutor(
                    1,
                    1,
                    0,
                    TimeUnit.MILLISECONDS,
                    new ArrayBlockingQueue<>(MAX_PENDIENTES),
                    tarea -> {
                        Thread hilo = new Thread(
                                tarea,
                                "alertas-listeners"
                        );
                        hilo.setDaemon(true);
                        return hilo;
                    },
                    new ThreadPoolExecutor.AbortPolicy()
            );

    SocketMonitor(
            Socket socket,
            ObjectInputStream in,
            Runnable alTerminar
    ) {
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

                if (!(recibido instanceof ReservaCreada evento)) {
                    return;
                }

                if (!entregar(evento)) {
                    return;
                }
            }

        } catch (IOException | ClassNotFoundException e) {
            // El servidor cerró el canal o envió datos inválidos.
        } finally {
            close();
            alTerminar.run();
        }
    }

    private boolean entregar(ReservaCreada evento) {

        synchronized (lock) {

            if (listeners.isEmpty()) {

                if (pendientes.size() >= MAX_PENDIENTES) {
                    System.err.println(
                            "Demasiadas alertas pendientes: " +
                                    "se cierra la sesión"
                    );
                    return false;
                }

                pendientes.add(evento);
                return true;
            }

            return programar(
                    List.copyOf(listeners),
                    evento
            );
        }
    }

    void addReservaListener(
            Consumer<ReservaCreada> listener
    ) {
        Objects.requireNonNull(listener);

        boolean saturado = false;

        synchronized (lock) {

            if (cerrado.get() || listeners.contains(listener)) {
                return;
            }

            boolean eraElPrimero = listeners.isEmpty();

            listeners.add(listener);

            if (eraElPrimero) {

                for (ReservaCreada evento : pendientes) {

                    if (!programar(List.of(listener), evento)) {
                        saturado = true;
                        break;
                    }
                }

                pendientes.clear();
            }
        }

        if (saturado) {
            close();
        }
    }


    private boolean programar(
            List<Consumer<ReservaCreada>> destinatarios,
            ReservaCreada evento
    ) {
        try {
            entregador.execute(
                    () -> avisar(destinatarios, evento)
            );

            return true;

        } catch (RejectedExecutionException e) {
            return false;
        }
    }

    void removeReservaListener(
            Consumer<ReservaCreada> listener
    ) {
        synchronized (lock) {
            listeners.remove(listener);
        }
    }

    private static void avisar(
            List<Consumer<ReservaCreada>> destinos,
            ReservaCreada evento
    ) {
        for (Consumer<ReservaCreada> listener : destinos) {

            try {
                listener.accept(evento);

            } catch (RuntimeException e) {
                System.err.println(
                        "Un listener de alertas falló: " + e
                );
            }
        }
    }

    @Override
    public void close() {

        if (!cerrado.compareAndSet(false, true)) {
            return;
        }

        try {
            socket.close();
        } catch (IOException ignorado) {
        }

        entregador.shutdownNow();

        synchronized (lock) {
            listeners.clear();
            pendientes.clear();
        }
    }
}
