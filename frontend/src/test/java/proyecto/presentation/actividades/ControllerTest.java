package proyecto.presentation.actividades;

import org.junit.jupiter.api.Test;
import proyecto.logic.ReservaService;
import javax.swing.*;
import java.beans.PropertyChangeEvent;
import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class ControllerTest {
    @Test void reporteEnSegundoPlanoSinDuplicados() throws Exception {
        probarReporte(false);
    }

    @Test void errorDeReporteReactivaControles() throws Exception {
        probarReporte(true);
    }

    private void probarReporte(boolean falla) throws Exception {
        Model model = new Model();
        FakeView view = new FakeView();
        Controller[] controller = new Controller[1];
        CountDownLatch liberar = new CountDownLatch(1);
        AtomicInteger llamadas = new AtomicInteger();
        SwingUtilities.invokeAndWait(() -> controller[0] = new Controller(model, view, servicio(() -> { }),
                (reservas, fecha) -> {
                    assertFalse(SwingUtilities.isEventDispatchThread());
                    llamadas.incrementAndGet();
                    assertEquals(view.fecha, fecha);
                    assertTrue(liberar.await(3, TimeUnit.SECONDS));
                    if (falla) throw new Exception("No hay permisos");
                    return Path.of("reporte-simulado.pdf");
                }));
        assertTrue(view.fin.await(3, TimeUnit.SECONDS));
        SwingUtilities.invokeAndWait(() -> {
            controller[0].imprimir(); controller[0].imprimir(); controller[0].cargar();
            assertTrue(view.ocupado);
        });
        liberar.countDown();
        assertTrue(view.reporteFin.await(3, TimeUnit.SECONDS));
        SwingUtilities.invokeAndWait(() -> {
            assertFalse(view.ocupado);
            if (falla) assertTrue(view.error.contains("No hay permisos"));
            else assertTrue(view.mensaje.contains("reporte-simulado.pdf"));
        });
        assertEquals(1, llamadas.get());
    }

    @Test void cargaFueraDelEdtSinDuplicadosYPublicaEnEdt() throws Exception {
        Model model = new Model();
        FakeView view = new FakeView();
        AtomicInteger llamadas = new AtomicInteger();
        CountDownLatch liberar = new CountDownLatch(1);
        ReservaService service = servicio(() -> {
            assertFalse(SwingUtilities.isEventDispatchThread());
            llamadas.incrementAndGet();
            assertTrue(liberar.await(3, TimeUnit.SECONDS));
        });
        SwingUtilities.invokeAndWait(() -> {
            Controller controller = new Controller(model, view, service);
            controller.cargar(); assertTrue(view.ocupado);
        });
        liberar.countDown();
        assertTrue(view.fin.await(3, TimeUnit.SECONDS));
        SwingUtilities.invokeAndWait(() -> {
            assertFalse(view.ocupado); assertEquals(view.fecha, model.getFecha());
            assertNull(view.error);
        });
        assertEquals(1, llamadas.get());
    }

    @Test void errorConservaFechaYDatosAnteriores() throws Exception {
        Model model = new Model();
        LocalDate anterior = model.getFecha();
        FakeView view = new FakeView();
        SwingUtilities.invokeAndWait(() -> new Controller(model, view, servicio(() -> { throw new Exception("Sin conexión"); })));
        assertTrue(view.fin.await(3, TimeUnit.SECONDS));
        SwingUtilities.invokeAndWait(() -> {
            assertEquals(anterior, model.getFecha()); assertTrue(model.getList().isEmpty());
            assertEquals("Sin conexión", view.error); assertFalse(view.ocupado);
        });
    }

    interface Consulta { void ejecutar() throws Exception; }
    private ReservaService servicio(Consulta consulta) {
        return (ReservaService) Proxy.newProxyInstance(ReservaService.class.getClassLoader(), new Class<?>[]{ReservaService.class},
                (proxy, method, args) -> {
                    if (!method.getName().equals("actividadesSemana")) throw new UnsupportedOperationException();
                    consulta.ejecutar(); return List.of();
                });
    }
    private static class FakeView implements ActividadesView {
        final LocalDate fecha = LocalDate.of(2026, 10, 26);
        final CountDownLatch fin = new CountDownLatch(1);
        final CountDownLatch reporteFin = new CountDownLatch(1);
        boolean ocupado;
        String error, mensaje;
        public void setController(Controller controller) { }
        public LocalDate getFechaReferencia() { return fecha; }
        public void setOcupado(boolean valor) { assertTrue(SwingUtilities.isEventDispatchThread()); ocupado = valor; }
        public void mostrarError(String mensaje) { assertTrue(SwingUtilities.isEventDispatchThread()); error = mensaje; fin.countDown(); reporteFin.countDown(); }
        public void mostrarMensaje(String mensaje) { assertTrue(SwingUtilities.isEventDispatchThread()); this.mensaje = mensaje; reporteFin.countDown(); }
        public JButton getCargarFld() { return null; }
        public JButton getImprimirFld() { return null; }
        public void propertyChange(PropertyChangeEvent event) {
            assertTrue(SwingUtilities.isEventDispatchThread());
            if (Model.LIST.equals(event.getPropertyName())) fin.countDown();
        }
    }
}
