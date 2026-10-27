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
    @Test void reporteUsaCargaAnteriorFueraDelEdt() throws Exception { probarReporte(false); }
    @Test void errorDeReporteReactivaControles() throws Exception { probarReporte(true); }

    private void probarReporte(boolean falla) throws Exception {
        FakeView view = new FakeView();
        LocalDate fechaOriginal = view.fecha;
        Categoria categoriaOriginal = view.categoria;
        AtomicInteger reportes = new AtomicInteger();
        CountDownLatch liberar = new CountDownLatch(1);
        ReservaService service = (ReservaService) Proxy.newProxyInstance(ReservaService.class.getClassLoader(), new Class<?>[]{ReservaService.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getCategorias" -> List.of(categoriaOriginal);
                    case "buscarRecursos" -> List.of(new proyecto.logic.Recurso());
                    case "calendarizarRecursos" -> List.of(List.of("Disponible"));
                    default -> throw new UnsupportedOperationException();
                });
        Controller[] controller = new Controller[1];
        SwingUtilities.invokeAndWait(() -> controller[0] = new Controller(new Model(), view, service,
                (fecha, categoria, recursos, horas, matriz) -> {
                    assertFalse(SwingUtilities.isEventDispatchThread());
                    reportes.incrementAndGet();
                    assertEquals(fechaOriginal, fecha); assertSame(categoriaOriginal, categoria);
                    assertEquals(1, recursos.size()); assertEquals("Disponible", matriz.get(0).get(0));
                    assertTrue(liberar.await(3, TimeUnit.SECONDS));
                    if (falla) throw new Exception("No hay permisos");
                    return java.nio.file.Path.of("calendarizacion-prueba.pdf");
                }));
        assertTrue(view.categorias.await(3, TimeUnit.SECONDS));
        SwingUtilities.invokeAndWait(controller[0]::cargar);
        assertTrue(view.matriz.await(3, TimeUnit.SECONDS));
        SwingUtilities.invokeAndWait(() -> {
            view.fecha = fechaOriginal.plusDays(1); view.categoria = new Categoria();
            controller[0].imprimir(); controller[0].imprimir(); controller[0].cargar();
            assertTrue(view.ocupado);
        });
        liberar.countDown();
        assertTrue(view.reporte.await(3, TimeUnit.SECONDS));
        SwingUtilities.invokeAndWait(() -> {
            assertFalse(view.ocupado);
            if (falla) assertTrue(view.error.contains("No hay permisos"));
            else assertTrue(view.mensaje.contains("calendarizacion-prueba.pdf"));
        });
        assertEquals(1, reportes.get());
    }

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
            assertFalse(view.ocupado); assertTrue(view.error.contains("Sin conexión")); controller[0].cargar();
        });
        assertTrue(view.categorias.await(3, TimeUnit.SECONDS));
        assertEquals(2, intentos.get());
    }

    private static class FakeView implements CalendarizacionView {
        Categoria categoria = new Categoria();
        LocalDate fecha = LocalDate.of(2026, 10, 27);
        final CountDownLatch reporte = new CountDownLatch(1);
        final CountDownLatch categorias = new CountDownLatch(1), matriz = new CountDownLatch(1), fallo = new CountDownLatch(1);
        boolean ocupado;
        String error, mensaje;
        public void setController(ActionListener controller) { }
        public LocalDate getFecha() { return fecha; }
        public Categoria getCategoriaSeleccionada() { return categoria; }
        public void setOcupado(boolean valor) { assertTrue(SwingUtilities.isEventDispatchThread()); ocupado = valor; }
        public void mostrarError(String mensaje) { assertTrue(SwingUtilities.isEventDispatchThread()); error = mensaje; fallo.countDown(); reporte.countDown(); }
        public void mostrarMensaje(String mensaje) { assertTrue(SwingUtilities.isEventDispatchThread()); this.mensaje = mensaje; reporte.countDown(); }
        public JButton getCargarButton() { return null; }
        public JButton getImprimirButton() { return null; }
        public void propertyChange(PropertyChangeEvent event) {
            assertTrue(SwingUtilities.isEventDispatchThread());
            if (Model.CATEGORIAS.equals(event.getPropertyName())) categorias.countDown();
            if (Model.MATRIZ.equals(event.getPropertyName())) matriz.countDown();
        }
    }
}
