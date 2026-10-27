package proyecto.proxy;

import proyecto.protocol.Request;
import proyecto.protocol.Response;
import proyecto.protocol.ReservaCreada;
import java.util.function.Consumer;

/** La implementación SocketTransport pertenece a la tarea de comunicación.
 * Dos sockets: SYNC para exchange, ASYNC para ReservaCreada, unidos por sid.
 * exchange serializa el ciclo completo de escritura/lectura en SYNC.
 * Solo SocketMonitor lee ASYNC. Nunca mezclar eventos con respuestas.
 * Los listeners se invocan fuera del EDT; presentación hace invokeLater.
 */
public interface RpcTransport extends AutoCloseable {
    Response exchange(Request request);
    void addReservaListener(Consumer<ReservaCreada> listener);
    void removeReservaListener(Consumer<ReservaCreada> listener);
    @Override void close();
}
