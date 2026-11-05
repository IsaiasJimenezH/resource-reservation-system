package proyecto.proxy;

import org.junit.jupiter.api.Test;
import proyecto.logic.*;
import proyecto.protocol.*;
import java.lang.reflect.Method;
import java.time.*;
import java.util.*;
import java.util.function.*;
import static org.junit.jupiter.api.Assertions.*;

class ServiceProxyTest {
    @Test void todasLasOperacionesUsanElContratoSinTocarBackend() throws Exception {
        for (Operation op : Operation.values()) {
            Method method = ReservaService.class.getMethod(op.method(), op.parameterTypes());
            Object[] args = Arrays.stream(op.parameterTypes()).map(this::argument).toArray();
            Object result = result(method.getReturnType());
            FakeTransport transport = new FakeTransport(request -> {
                assertEquals(op, request.operation());
                assertArrayEquals(args, request.arguments());
                return Response.success(request.id(), result);
            });
            assertEquals(result, method.invoke(new ServiceProxy(transport), args));
            assertEquals(1, transport.calls);
        }
    }

    @Test void propagaErroresDeNegocioYRechazaRespuestasAjenas() {
        ServiceProxy failed = new ServiceProxy(new FakeTransport(r -> Response.failure(r.id(), "CONFLICT", "Ocupado")));
        ServiceException error = assertThrows(ServiceException.class, failed::getRecursos);
        assertEquals("CONFLICT", error.getCodigo());
        ServiceProxy wrong = new ServiceProxy(new FakeTransport(r -> Response.success(UUID.randomUUID(), List.of())));
        assertEquals("PROTOCOL_ERROR", assertThrows(ServiceException.class, wrong::getRecursos).getCodigo());
        ServiceProxy empty = new ServiceProxy(new FakeTransport(r -> null));
        assertThrows(ServiceException.class, empty::getRecursos);
    }

    @Test void delegaListenersYCierre() {
        FakeTransport transport = new FakeTransport(r -> Response.success(r.id(), null));
        ServiceProxy proxy = new ServiceProxy(transport);
        Consumer<ReservaCreada> listener = event -> {};
        proxy.addReservaListener(listener);
        assertSame(listener, transport.listener);
        proxy.removeReservaListener(listener);
        assertNull(transport.listener);
        proxy.close();
        assertTrue(transport.closed);
    }

    @Test void transportePendienteNoSimulaExito() {
        ServiceException error = assertThrows(ServiceException.class,
                () -> new ServiceProxy(new PendingTransport()).getCategorias());
        assertEquals("NOT_IMPLEMENTED", error.getCodigo());
    }

    @Test void proxyPorDefectoSinSesionFallaSinAbrirRed() {
        ServiceProxy proxy = new ServiceProxy();
        ServiceException sinSesion = assertThrows(ServiceException.class, proxy::getCategorias);
        assertEquals("NETWORK", sinSesion.getCodigo());
        ServiceException sinAlertas = assertThrows(ServiceException.class,
                () -> proxy.addReservaListener(evento -> { }));
        assertEquals("AUTH", sinAlertas.getCodigo());
        proxy.close();
    }

    private Object argument(Class<?> type) {
        if (type == String.class) return "ejemplo";
        if (type == LocalDate.class) return LocalDate.of(2030, 1, 1);
        if (type == LocalTime.class) return LocalTime.of(9, 0);
        return result(type);
    }
    private Object result(Class<?> type) {
        if (type == void.class) return null;
        if (type == List.class) return List.of();
        if (type == Map.class) return Map.of();
        try { return type.getConstructor().newInstance(); }
        catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }
    private static class FakeTransport implements RpcTransport {
        final Function<Request, Response> response;
        int calls;
        boolean closed;
        Consumer<ReservaCreada> listener;
        FakeTransport(Function<Request, Response> response) { this.response = response; }
        public Response exchange(Request request) { calls++; return response.apply(request); }
        public void addReservaListener(Consumer<ReservaCreada> listener) { this.listener = listener; }
        public void removeReservaListener(Consumer<ReservaCreada> listener) { if (this.listener == listener) this.listener = null; }
        public void close() { closed = true; }
    }
}
