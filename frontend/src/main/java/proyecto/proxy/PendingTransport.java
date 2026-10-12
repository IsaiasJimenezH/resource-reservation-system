package proyecto.proxy;

import proyecto.logic.ServiceException;
import proyecto.protocol.*;
import java.util.function.Consumer;

/** Marcador explícito; nunca simula operaciones exitosas ni se conecta a MySQL. */
final class PendingTransport implements RpcTransport {
    @Override public Response exchange(Request request) {
        throw new ServiceException("NOT_IMPLEMENTED", "Falta implementar SocketTransport. "
                + "Consulta docs/TRABAJO_EN_EQUIPO.md, tarea de comunicación.");
    }
    @Override public void addReservaListener(Consumer<ReservaCreada> listener) {
        throw new ServiceException("NOT_IMPLEMENTED", "El transporte de eventos está pendiente");
    }
    @Override public void removeReservaListener(Consumer<ReservaCreada> listener) { }
    @Override public void close() { }
}
