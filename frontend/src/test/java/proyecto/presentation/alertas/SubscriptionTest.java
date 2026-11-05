package proyecto.presentation.alertas;

import org.junit.jupiter.api.Test;
import proyecto.logic.*;
import proyecto.protocol.*;
import proyecto.proxy.*;
import proyecto.presentation.MainPanel;
import javax.swing.*;
import java.awt.BorderLayout;
import java.util.UUID;
import java.util.function.Consumer;
import static org.junit.jupiter.api.Assertions.*;

class SubscriptionTest {
    @Test void recibeEventosRetiraListenerYNoHaceRpcParaDescartar() throws Exception {
        FakeTransport transport = new FakeTransport();
        Model model = new Model();
        Controller controller = new Controller(model, "YO");
        Subscription subscription = new Subscription(new ServiceProxy(transport), controller);
        var evento = evento();
        transport.listener.accept(evento);
        SwingUtilities.invokeAndWait(() -> assertEquals(1, model.getList().size()));
        controller.descartar(evento);
        SwingUtilities.invokeAndWait(() -> assertTrue(model.getList().isEmpty()));
        Consumer<ReservaCreada> tardio = transport.listener;
        subscription.close();
        subscription.close();
        tardio.accept(evento());
        SwingUtilities.invokeAndWait(() -> assertTrue(model.getList().isEmpty()));
        assertNull(transport.listener);
        assertEquals(1, transport.removes);
        assertEquals(0, transport.requests);
    }

    @Test void falloDeRegistroNoSeOcultaNiDejaReceptorActivo() throws Exception {
        FakeTransport transport = new FakeTransport();
        transport.fail = true;
        Model model = new Model();
        Controller controller = new Controller(model, "YO");
        assertThrows(ServiceException.class, () -> new Subscription(new ServiceProxy(transport), controller));
        assertNull(transport.listener);
        controller.accept(evento());
        SwingUtilities.invokeAndWait(() -> assertTrue(model.getList().isEmpty()));
    }

    @Test void alertasFueraDeLasPestanasParaCualquierRol() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for (Rol rol : Rol.values()) {
                JTabbedPane tabs = new JTabbedPane();
                tabs.addTab(rol.name(), new JPanel());
                tabs.addTab("Estadísticas", new JPanel());
                JPanel alertas = new JPanel();
                MainPanel main = new MainPanel(tabs, alertas);
                tabs.setSelectedIndex(1);
                assertSame(main, alertas.getParent());
                assertTrue(alertas.isVisible());
                assertEquals(-1, tabs.indexOfComponent(alertas));
                assertSame(alertas, ((BorderLayout) main.getLayout()).getLayoutComponent(BorderLayout.EAST));
            }
        });
    }

    private ReservaCreada evento() {
        Reserva reserva = new Reserva();
        reserva.setFuncionario(new Funcionario("OTRO", "Prueba", "0000"));
        return new ReservaCreada(UUID.randomUUID(), reserva);
    }

    private static class FakeTransport implements RpcTransport {
        Consumer<ReservaCreada> listener;
        int removes, requests;
        boolean fail;
        public Response exchange(Request request) { requests++; throw new AssertionError("No debe haber RPC"); }
        public void addReservaListener(Consumer<ReservaCreada> listener) {
            this.listener = listener;
            if (fail) throw new ServiceException("NETWORK", "Fallo simulado");
        }
        public void removeReservaListener(Consumer<ReservaCreada> listener) {
            removes++;
            if (this.listener == listener) this.listener = null;
        }
        public void close() {}
    }
}
