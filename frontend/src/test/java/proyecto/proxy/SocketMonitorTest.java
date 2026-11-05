package proyecto.proxy;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import proyecto.logic.EstadoReserva;
import proyecto.logic.Funcionario;
import proyecto.logic.Reserva;
import proyecto.protocol.ReservaCreada;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(30)
class SocketMonitorTest {

    private Enlace enlace;

    @AfterEach
    void cerrar() {
        if (enlace != null) enlace.close();
    }

    /**
     * Dos sockets conectados entre sí en esta misma máquina:
     * el "servidor" (el test, que manda alertas) y el "cliente" (el que lee el SocketMonitor).
     */
    private static final class Enlace implements AutoCloseable {
        private final ServerSocket puerto;
        private final Socket delServidor;
        private final Socket delCliente;
        private final ObjectOutputStream salidaDelServidor;
        private final SocketMonitor monitor;
        private final AtomicInteger vecesTerminado = new AtomicInteger();
        private final CountDownLatch terminado = new CountDownLatch(1);

        Enlace() throws IOException {
            puerto = new ServerSocket(0);
            delCliente = new Socket("127.0.0.1", puerto.getLocalPort());
            delServidor = puerto.accept();
            salidaDelServidor = new ObjectOutputStream(delServidor.getOutputStream());
            salidaDelServidor.flush();   // el servidor escribe primero la cabecera del stream
            ObjectInputStream entradaDelCliente = new ObjectInputStream(delCliente.getInputStream());
            ProtocolFilter.apply(entradaDelCliente);
            monitor = new SocketMonitor(delCliente, entradaDelCliente, () -> {
                vecesTerminado.incrementAndGet();
                terminado.countDown();
            });
            monitor.start();
        }

        void enviar(Object objeto) throws IOException {
            salidaDelServidor.reset();
            salidaDelServidor.writeObject(objeto);
            salidaDelServidor.flush();
        }

        boolean esperarQueTermine(int segundos) throws InterruptedException {
            return terminado.await(segundos, TimeUnit.SECONDS);
        }

        @Override
        public void close() {
            monitor.close();
            try { delServidor.close(); } catch (IOException ignorado) { }
            try { puerto.close(); } catch (IOException ignorado) { }
        }
    }

    // ---------- ayudas ----------

    private static ReservaCreada alerta(String actividad) {
        Reserva reserva = new Reserva("R-" + actividad, new Funcionario("ana", "Ana", "1111"), actividad,
                LocalDate.of(2030, 1, 1), LocalTime.of(8, 0), LocalTime.of(9, 0), new ArrayList<>(),
                EstadoReserva.ACTIVA);
        return new ReservaCreada(UUID.randomUUID(), reserva);
    }

    private static boolean esperarHasta(BooleanSupplier condicion, int maxMs) throws InterruptedException {
        long limite = System.currentTimeMillis() + maxMs;
        while (!condicion.getAsBoolean()) {
            if (System.currentTimeMillis() > limite) return false;
            Thread.sleep(20);
        }
        return true;
    }

    private static List<String> actividades(List<ReservaCreada> alertas) {
        return alertas.stream().map(a -> a.reserva().getActividad()).toList();
    }

    // ---------- entrega de alertas ----------

    @Test
    void lasAlertasQueLlegaronAntesDelListenerSeEntreganEnOrdenAlRegistrarlo() throws Exception {
        enlace = new Enlace();
        enlace.enviar(alerta("uno"));
        enlace.enviar(alerta("dos"));
        enlace.enviar(alerta("tres"));
        Thread.sleep(300); // damos tiempo a que lleguen antes de que alguien las escuche
        List<ReservaCreada> recibidas = new CopyOnWriteArrayList<>();

        enlace.monitor.addReservaListener(recibidas::add);

        assertTrue(esperarHasta(() -> recibidas.size() == 3, 3000));
        assertEquals(List.of("uno", "dos", "tres"), actividades(recibidas));
    }

    @Test
    void unaAlertaPosteriorAlListenerLlega() throws Exception {
        enlace = new Enlace();
        List<ReservaCreada> recibidas = new CopyOnWriteArrayList<>();
        enlace.monitor.addReservaListener(recibidas::add);

        enlace.enviar(alerta("nueva"));

        assertTrue(esperarHasta(() -> recibidas.size() == 1, 3000));
        assertEquals("nueva", recibidas.get(0).reserva().getActividad());
    }

    @Test
    void unListenerQueFallaNoImpideQueOtroRecibaNiDetieneAlMonitor() throws Exception {
        enlace = new Enlace();
        List<ReservaCreada> recibidas = new CopyOnWriteArrayList<>();
        enlace.monitor.addReservaListener(alerta -> { throw new RuntimeException("listener roto"); });
        enlace.monitor.addReservaListener(recibidas::add);

        enlace.enviar(alerta("primera"));
        enlace.enviar(alerta("segunda"));

        assertTrue(esperarHasta(() -> recibidas.size() == 2, 3000));
        assertEquals(0, enlace.vecesTerminado.get());
    }

    @Test
    void unListenerRetiradoDejaDeRecibir() throws Exception {
        enlace = new Enlace();
        List<ReservaCreada> delPrimero = new CopyOnWriteArrayList<>();
        List<ReservaCreada> delSegundo = new CopyOnWriteArrayList<>();
        Consumer<ReservaCreada> primero = delPrimero::add;
        enlace.monitor.addReservaListener(primero);
        enlace.monitor.addReservaListener(delSegundo::add);
        enlace.enviar(alerta("antes"));
        assertTrue(esperarHasta(() -> delSegundo.size() == 1 && delPrimero.size() == 1, 3000));

        enlace.monitor.removeReservaListener(primero);
        enlace.enviar(alerta("despues"));

        assertTrue(esperarHasta(() -> delSegundo.size() == 2, 3000));
        assertEquals(1, delPrimero.size());
    }

    // ---------- cuando el canal se cae ----------

    @Test
    void cuandoElServidorCierraElCanalSeAvisaUnaSolaVez() throws Exception {
        enlace = new Enlace();

        enlace.delServidor.close();

        assertTrue(enlace.esperarQueTermine(3));
        Thread.sleep(200);
        assertEquals(1, enlace.vecesTerminado.get());
    }

    @Test
    void conDemasiadasAlertasSinListenerSeCierraLaSesion() throws Exception {
        enlace = new Enlace();

        for (int i = 0; i <= 100; i++) {          // el límite es 100: la alerta 101 ya no cabe
            enlace.enviar(alerta("a" + i));
        }

        assertTrue(enlace.esperarQueTermine(3));
    }

    @Test
    void unObjetoQueNoEsUnaAlertaCierraLaSesion() throws Exception {
        enlace = new Enlace();

        enlace.enviar("esto no es una alerta");

        assertTrue(enlace.esperarQueTermine(3));
    }

    @Test
    void cerrarElMonitorDesdeAfueraDespiertaAlHiloQueEstabaEsperando() throws Exception {
        enlace = new Enlace();

        enlace.monitor.close();

        assertTrue(enlace.esperarQueTermine(3));
        assertEquals(1, enlace.vecesTerminado.get());
    }
}