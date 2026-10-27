package proyecto.presentation.login;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import proyecto.logic.ReservaService;
import proyecto.logic.Sesion;
import proyecto.logic.Usuario;
import javax.swing.SwingUtilities;
import java.lang.reflect.Proxy;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class ControllerTest {
    @AfterEach void limpiar() throws Exception { SwingUtilities.invokeAndWait(Sesion::cerrar); }

    @Test void ingresoEnSegundoPlanoSinDuplicados() throws Exception {
        FakeView view = new FakeView();
        CountDownLatch inicio = new CountDownLatch(1), liberar = new CountDownLatch(1);
        AtomicInteger llamadas = new AtomicInteger();
        Usuario usuario = new Usuario();
        ReservaService service = servicio(() -> {
            assertFalse(SwingUtilities.isEventDispatchThread());
            llamadas.incrementAndGet(); inicio.countDown();
            assertTrue(liberar.await(3, TimeUnit.SECONDS));
            return usuario;
        });
        Controller controller = new Controller(new Model(), view, service);
        SwingUtilities.invokeAndWait(() -> { controller.login(); controller.login(); assertTrue(view.ocupado); });
        assertTrue(inicio.await(3, TimeUnit.SECONDS));
        liberar.countDown();
        assertTrue(view.finalizado.await(3, TimeUnit.SECONDS));
        SwingUtilities.invokeAndWait(() -> assertSame(usuario, Sesion.getUsuario()));
        assertEquals(1, llamadas.get());
    }

    @Test void errorPermiteReintentar() throws Exception {
        FakeView view = new FakeView();
        Controller controller = new Controller(new Model(), view, servicio(() -> { throw new Exception("Credenciales incorrectas"); }));
        SwingUtilities.invokeAndWait(controller::login);
        assertTrue(view.finalizado.await(3, TimeUnit.SECONDS));
        SwingUtilities.invokeAndWait(() -> {
            assertFalse(view.ocupado); assertTrue(view.limpiado);
            assertEquals("Credenciales incorrectas", view.error); assertFalse(Sesion.isLoggedIn());
        });
    }

    @Test void cancelarIgnoraRespuestaTardia() throws Exception {
        FakeView view = new FakeView();
        CountDownLatch inicio = new CountDownLatch(1), liberar = new CountDownLatch(1), terminado = new CountDownLatch(1);
        Controller controller = new Controller(new Model(), view, servicio(() -> {
            inicio.countDown();
            boolean listo = false;
            while (!listo) { try { listo = liberar.await(3, TimeUnit.SECONDS); } catch (InterruptedException ignored) { } }
            terminado.countDown(); return new Usuario();
        }));
        SwingUtilities.invokeAndWait(controller::login);
        assertTrue(inicio.await(3, TimeUnit.SECONDS));
        SwingUtilities.invokeAndWait(controller::cancelar);
        liberar.countDown();
        assertTrue(terminado.await(3, TimeUnit.SECONDS));
        SwingUtilities.invokeAndWait(() -> { assertFalse(Sesion.isLoggedIn()); assertEquals(1, view.cierres); });
    }

    @Test void cambioExitosoUsaUnaSesionSinBloquear() throws Exception {
        FakeView view = new FakeView();
        view.datos = new String[]{"prueba", "anterior", "nueva", "nueva"};
        Usuario usuario = new Usuario();
        AtomicInteger logins = new AtomicInteger(), cambios = new AtomicInteger();
        ReservaService service = (ReservaService) Proxy.newProxyInstance(ReservaService.class.getClassLoader(), new Class<?>[]{ReservaService.class},
                (proxy, method, args) -> {
                    assertFalse(SwingUtilities.isEventDispatchThread());
                    if (method.getName().equals("login")) { logins.incrementAndGet(); return usuario; }
                    if (method.getName().equals("changePassword")) {
                        cambios.incrementAndGet(); assertSame(usuario, args[0]);
                        assertEquals("anterior", args[1]); assertEquals("nueva", args[2]); return null;
                    }
                    throw new UnsupportedOperationException();
                });
        Controller controller = new Controller(new Model(), view, service);
        SwingUtilities.invokeAndWait(() -> { controller.cambiarClave(); controller.login(); controller.cambiarClave(); });
        assertTrue(view.finalizado.await(3, TimeUnit.SECONDS));
        SwingUtilities.invokeAndWait(() -> { assertSame(usuario, Sesion.getUsuario()); assertNotNull(view.mensaje); });
        assertEquals(1, logins.get()); assertEquals(1, cambios.get());
    }

    @Test void confirmacionInvalidaNoLlamaServidor() throws Exception {
        FakeView view = new FakeView();
        view.datos = new String[]{"prueba", "anterior", "nueva", "otra"};
        Controller controller = new Controller(new Model(), view, servicio(() -> { fail("No debe autenticar"); return null; }));
        SwingUtilities.invokeAndWait(() -> {
            controller.cambiarClave(); assertNotNull(view.error); assertFalse(view.ocupado);
        });
    }

    @Test void errorDespuesDeAutenticarCierraSesion() throws Exception {
        FakeView view = new FakeView();
        view.datos = new String[]{"prueba", "anterior", "nueva", "nueva"};
        ReservaService service = (ReservaService) Proxy.newProxyInstance(ReservaService.class.getClassLoader(), new Class<?>[]{ReservaService.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("login")) return new Usuario();
                    throw new Exception("Respuesta perdida");
                });
        Controller controller = new Controller(new Model(), view, service);
        SwingUtilities.invokeAndWait(controller::cambiarClave);
        assertTrue(view.finalizado.await(3, TimeUnit.SECONDS));
        SwingUtilities.invokeAndWait(() -> {
            assertFalse(Sesion.isLoggedIn()); assertEquals(1, view.cierres);
            assertTrue(view.error.contains("podría haberse aplicado"));
        });
    }

    @Test void cancelarCambioDuranteLoginNoEnviaEscritura() throws Exception {
        FakeView view = new FakeView();
        view.datos = new String[]{"prueba", "anterior", "nueva", "nueva"};
        CountDownLatch inicio = new CountDownLatch(1), liberar = new CountDownLatch(1), fin = new CountDownLatch(1);
        AtomicInteger cambios = new AtomicInteger();
        ReservaService service = (ReservaService) Proxy.newProxyInstance(ReservaService.class.getClassLoader(), new Class<?>[]{ReservaService.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("login")) {
                        inicio.countDown();
                        try { liberar.await(3, TimeUnit.SECONDS); } catch (InterruptedException ignored) { }
                        fin.countDown(); return new Usuario();
                    }
                    cambios.incrementAndGet(); return null;
                });
        Controller controller = new Controller(new Model(), view, service);
        SwingUtilities.invokeAndWait(controller::cambiarClave);
        assertTrue(inicio.await(3, TimeUnit.SECONDS));
        SwingUtilities.invokeAndWait(controller::cancelar);
        liberar.countDown(); assertTrue(fin.await(3, TimeUnit.SECONDS));
        SwingUtilities.invokeAndWait(() -> { assertFalse(Sesion.isLoggedIn()); assertEquals(1, view.cierres); });
        assertEquals(0, cambios.get());
    }

    interface Login { Usuario ejecutar() throws Exception; }
    private ReservaService servicio(Login login) {
        return (ReservaService) Proxy.newProxyInstance(ReservaService.class.getClassLoader(), new Class<?>[]{ReservaService.class},
                (proxy, method, args) -> { if (method.getName().equals("login")) return login.ejecutar(); throw new UnsupportedOperationException(); });
    }
    private static class FakeView implements LoginView {
        final CountDownLatch finalizado = new CountDownLatch(1);
        boolean ocupado, limpiado; String error, mensaje; int cierres;
        String[] datos;
        public void setController(Controller c) { }
        public void setVisible(boolean visible) { }
        public void dispose() { assertTrue(SwingUtilities.isEventDispatchThread()); cierres++; finalizado.countDown(); }
        public String getId() { return "prueba"; }
        public String getClave() { return "clave-prueba"; }
        public void setId(String id) { }
        public void limpiarClave() { limpiado = true; }
        public String[] solicitarCambioClave() { return datos; }
        public void mostrarError(String mensaje) { assertTrue(SwingUtilities.isEventDispatchThread()); error = mensaje; finalizado.countDown(); }
        public void mostrarMensaje(String mensaje) { assertTrue(SwingUtilities.isEventDispatchThread()); this.mensaje = mensaje; }
        public void setOcupado(boolean valor) { assertTrue(SwingUtilities.isEventDispatchThread()); ocupado = valor; }
    }
}
