package proyecto.presentation.alertas;

import proyecto.proxy.ServiceProxy;
import java.util.Objects;

/** Enlace de la presentación con el proxy; no conoce sockets ni MySQL. */
public final class Subscription implements AutoCloseable {
    private final ServiceProxy proxy;
    private final Controller controller;
    private boolean closed;

    public Subscription(ServiceProxy proxy, Controller controller) {
        this.proxy = Objects.requireNonNull(proxy);
        this.controller = Objects.requireNonNull(controller);
        try {
            proxy.addReservaListener(controller);
        } catch (RuntimeException error) {
            controller.close();
            try { proxy.removeReservaListener(controller); }
            catch (RuntimeException cleanup) { error.addSuppressed(cleanup); }
            throw error; // No fingir que hay notificaciones si falla el transporte.
        }
    }

    @Override public synchronized void close() {
        if (closed) return;
        closed = true;
        controller.close();
        proxy.removeReservaListener(controller);
    }
}
