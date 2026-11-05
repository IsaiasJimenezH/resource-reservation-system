package proyecto.proxy;

import proyecto.protocol.Request;
import proyecto.protocol.Response;
import proyecto.protocol.ReservaCreada;
import java.util.function.Consumer;


public interface RpcTransport extends AutoCloseable {
    Response exchange(Request request);
    void addReservaListener(Consumer<ReservaCreada> listener);
    void removeReservaListener(Consumer<ReservaCreada> listener);
    @Override void close();
}
