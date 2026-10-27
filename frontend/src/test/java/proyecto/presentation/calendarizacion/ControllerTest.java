package proyecto.presentation.calendarizacion;

import org.junit.jupiter.api.Test;
import proyecto.logic.Categoria;
import proyecto.logic.ReservaService;
import javax.swing.*;
import java.awt.event.ActionListener;
import java.beans.PropertyChangeEvent;
import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class ControllerTest {
    @Test void consultasFueraDelEdtYPublicacionSinDuplicados() throws Exception {
        FakeView view = new FakeView();
        Model model = new Model();
        CountDownLatch liberar = new CountDownLatch(1);
        AtomicInteger consultas = new AtomicInteger();
        ReservaService service = (ReservaService) Proxy.newProxyInstance(ReservaService.class.getClassLoader(), new Class<?>[]{ReservaService.class},
                (proxy, method, args) -> {
                    assertFalse(SwingUtilities.isEventDispatchThread());
                    return switch (method.getName()) {
                        case "getCategorias" -> List.of(view.categoria);
                        case "buscarRecursos" -> {
                            consultas.incrementAndGet();
                            assertTrue(liberar.await(3, TimeUnit.SECONDS)); yield List.of();
                        }
                        case "calendarizarRecursos" -> List.of();
                        default -> throw new UnsupportedOperationException();
                    };
                });
        Controller[] controller = new Controller[1];
        SwingUtilities.invokeAndWait(() -> controller[0] = new Controller(model, view, service));
        assertTrue(view.categorias.await(3, TimeUnit.SECONDS));
        SwingUtilities.invokeAndWait(() -> {
            controller[0].cargar(); controller[0].cargar(); assertTrue(view.ocupado);
        });
        liberar.countDown();
        assertTrue(view.matriz.await(3, TimeUnit.SECONDS));
        SwingUtilities.invokeAndWait(() -> { assertFalse(view.ocupado); assertNull(view.error); });
        assertEquals(1, consultas.get());
    }

    @Test void categoriasFallidasPuedenReintentarse() throws Exception {
        FakeView view = new FakeView();
        AtomicInteger intentos = new AtomicInteger();
        ReservaService service = (ReservaService) Proxy.newProxyInstance(ReservaService.class.getClassLoader(), new Class<?>[]{ReservaService.class},
                (proxy, method, args) -> {
                    assertFalse(SwingUtilities.isEventDispatchThread());
                    if (intentos.incrementAndGet() == 1) throw new IllegalStateException("Sin conexión");
                    return List.of(view.categoria);
                });
        Controller[] controller = new Controller[1];
        SwingUtilities.invokeAndWait(() -> controller[0] = new Controller(new Model(), view, service));
        assertTrue(view.fallo.await(3, TimeUnit.SECONDS));
        SwingUtilities.invokeAndWait(() -> {
            assertFalse(view.ocupado); assertEquals("Sin conexión", view.error); controller[0].cargar();
        });
        assertTrue(view.categorias.await(3, TimeUnit.SECONDS));
        assertEquals(2, intentos.get());
    }

    private static class FakeView implements CalendarizacionView {
        final Categoria categoria = new Categoria();
        final CountDownLatch categorias = new CountDownLatch(1), matriz = new CountDownLatch(1), fallo = new CountDownLatch(1);
        boolean ocupado;
        String error;
        public void setController(ActionListener controller) { }
        public LocalDate getFecha() { return LocalDate.of(2026, 10, 27); }
        public Categoria getCategoriaSeleccionada() { return categoria; }
        public void setOcupado(boolean valor) { assertTrue(SwingUtilities.isEventDispatchThread()); ocupado = valor; }
        public void mostrarError(String mensaje) { assertTrue(SwingUtilities.isEventDispatchThread()); error = mensaje; fallo.countDown(); }
        public void mostrarMensaje(String mensaje) { }
        public JButton getCargarButton() { return null; }
        public JButton getImprimirButton() { return null; }
        public void propertyChange(PropertyChangeEvent event) {
            assertTrue(SwingUtilities.isEventDispatchThread());
            if (Model.CATEGORIAS.equals(event.getPropertyName())) categorias.countDown();
            if (Model.MATRIZ.equals(event.getPropertyName())) matriz.countDown();
        }
    }
}
