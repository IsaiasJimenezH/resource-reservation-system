package proyecto.proxy;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import proyecto.logic.EstadoReserva;
import proyecto.logic.Funcionario;
import proyecto.logic.Reserva;
import proyecto.logic.ServiceException;
import proyecto.logic.Usuario;
import proyecto.protocol.Operation;
import proyecto.protocol.Request;
import proyecto.protocol.ReservaCreada;
import proyecto.protocol.Response;

import java.io.IOException;
import java.net.ServerSocket;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Prueba de integración del SocketTransport: usa sockets de verdad contra un ServidorFalso
 * (un servidor de mentira que habla el protocolo y puede fallar a propósito).
 */
@Timeout(60)
class SocketTransportIT {

    private ServidorFalso servidor;
    private final List<SocketTransport> transportes = new CopyOnWriteArrayList<>();

    @BeforeEach
    void arrancarServidor() throws Exception {
        servidor = ServidorFalso.iniciar();
    }

    @AfterEach
    void apagarTodo() {
        transportes.forEach(SocketTransport::close);
        servidor.close();
    }

    // ---------- ayudas ----------

    private SocketTransport transporte(int timeoutPeticionMs) {
        SocketTransport transporte = new SocketTransport("127.0.0.1", servidor.puerto(), 2_000, timeoutPeticionMs);
        transportes.add(transporte);
        return transporte;
    }

    private SocketTransport transporte() {
        return transporte(5_000);
    }

    private static Response login(SocketTransport transporte, String clave) {
        return transporte.exchange(new Request(Operation.LOGIN, "ana", clave));
    }

    private static Response consulta(SocketTransport transporte, String texto) {
        return transporte.exchange(new Request(Operation.BUSCAR_CATEGORIAS, texto));
    }

    private static String codigo(Response respuesta) {
        return respuesta.error() == null ? "OK" : respuesta.error().code();
    }

    private static void assertError(String esperado, Response respuesta) {
        assertNotNull(respuesta.error(), "se esperaba el error " + esperado);
        assertEquals(esperado, respuesta.error().code());
    }

    private static ReservaCreada alerta(String actividad) {
        Reserva reserva = new Reserva("R-" + actividad, new Funcionario("luis", "Luis", "2222"), actividad,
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

    // ---------- login y sesión ----------

    @Test
    void crearElTransporteNoAbreNingunaConexion() throws Exception {
        transporte();

        Thread.sleep(300);

        assertEquals(0, servidor.saludosSyncRecibidos());
    }

    @Test
    void unLoginCorrectoDevuelveElUsuarioYAbreLosDosCanales() {
        SocketTransport transporte = transporte();

        Response respuesta = login(transporte, "ok");

        assertNull(respuesta.error());
        assertEquals("ana", ((Usuario) respuesta.result()).getId());
        assertEquals(1, servidor.sesionesConAlertas());
    }

    @Test
    void unLoginConClaveMalaDevuelveElErrorDelServidorYNoDejaConexionesAbiertas() throws Exception {
        SocketTransport transporte = transporte();

        Response respuesta = login(transporte, "mal");

        assertError("AUTH", respuesta);
        assertEquals("ID o clave incorrectos", respuesta.error().message());
        assertTrue(esperarHasta(() -> servidor.sesionesActivas() == 0, 3000));
    }

    @Test
    void sePuedeReintentarElLoginDespuesDeUnFallo() {
        SocketTransport transporte = transporte();

        assertError("AUTH", login(transporte, "mal"));
        Response segundo = login(transporte, "ok");

        assertNull(segundo.error());
        assertNull(consulta(transporte, "x").error());
    }

    @Test
    void unSegundoLoginEmpiezaUnaSesionNuevaYCierraLaAnterior() throws Exception {
        SocketTransport transporte = transporte();
        assertNull(login(transporte, "ok").error());
        assertNull(login(transporte, "ok").error());
        BlockingQueue<ReservaCreada> recibidas = new LinkedBlockingQueue<>();
        transporte.addReservaListener(recibidas::add);

        assertEquals(2, servidor.saludosSyncRecibidos());
        assertTrue(esperarHasta(() -> servidor.sesionesActivas() == 1, 3000), "la sesión anterior debía cerrarse");
        servidor.enviarAlertaATodos(alerta("para la sesión nueva"));
        assertNotNull(recibidas.poll(3, TimeUnit.SECONDS));
    }

    @Test
    void sinLoginLasOperacionesFallanConNetwork() {
        SocketTransport transporte = transporte();

        assertError("NETWORK", consulta(transporte, "x"));
    }

    @Test
    void sinLoginNoSePuedeEscucharAlertas() {
        SocketTransport transporte = transporte();

        ServiceException error = assertThrows(ServiceException.class, () -> transporte.addReservaListener(a -> { }));

        assertEquals("AUTH", error.getCodigo());
    }

    @Test
    void elServiceProxyUsaElTransporteParaElLogin() {
        ServiceProxy proxy = new ServiceProxy(transporte());

        Usuario usuario = proxy.login("ana", "ok");
        ServiceException error = assertThrows(ServiceException.class, () -> proxy.login("ana", "mal"));

        assertEquals("ana", usuario.getId());
        assertEquals("AUTH", error.getCodigo());
        assertEquals("ID o clave incorrectos", error.getMessage());
    }

    // ---------- alertas ----------

    @Test
    void lasAlertasDelServidorLlegaranAlListener() throws Exception {
        SocketTransport transporte = transporte();
        login(transporte, "ok");
        BlockingQueue<ReservaCreada> recibidas = new LinkedBlockingQueue<>();
        transporte.addReservaListener(recibidas::add);

        servidor.enviarAlertaATodos(alerta("reunión"));

        ReservaCreada llegada = recibidas.poll(3, TimeUnit.SECONDS);
        assertNotNull(llegada);
        assertEquals("reunión", llegada.reserva().getActividad());
    }

    @Test
    void unaAlertaQueLlegoAntesDeRegistrarElListenerSeEntregaAlRegistrarlo() throws Exception {
        SocketTransport transporte = transporte();
        login(transporte, "ok");
        servidor.enviarAlertaATodos(alerta("temprana"));
        Thread.sleep(300); // que llegue antes de que alguien la escuche
        BlockingQueue<ReservaCreada> recibidas = new LinkedBlockingQueue<>();

        transporte.addReservaListener(recibidas::add);

        ReservaCreada llegada = recibidas.poll(3, TimeUnit.SECONDS);
        assertNotNull(llegada);
        assertEquals("temprana", llegada.reserva().getActividad());
    }

    @Test
    void unListenerRetiradoDejaDeRecibirAlertas() throws Exception {
        SocketTransport transporte = transporte();
        login(transporte, "ok");
        BlockingQueue<ReservaCreada> delPrimero = new LinkedBlockingQueue<>();
        BlockingQueue<ReservaCreada> delSegundo = new LinkedBlockingQueue<>();
        Consumer<ReservaCreada> primero = delPrimero::add;
        transporte.addReservaListener(primero);
        transporte.addReservaListener(delSegundo::add);
        transporte.removeReservaListener(primero);

        servidor.enviarAlertaATodos(alerta("una"));

        assertNotNull(delSegundo.poll(3, TimeUnit.SECONDS));
        assertNull(delPrimero.poll(300, TimeUnit.MILLISECONDS));
    }

    // ---------- peticiones ----------

    @Test
    void treintaPeticionesALaVezRecibenCadaUnaSuPropiaRespuesta() throws Exception {
        servidor.respondiendo(peticion -> {
            Thread.sleep(ThreadLocalRandom.current().nextInt(5));
            return Response.success(peticion.id(), peticion.arguments()[0]);   // devuelve lo mismo que recibió
        });
        SocketTransport transporte = transporte();
        login(transporte, "ok");

        ExecutorService hilos = Executors.newFixedThreadPool(30);
        List<Future<Boolean>> resultados = new ArrayList<>();
        for (int n = 0; n < 30; n++) {
            String texto = "texto-" + n;
            resultados.add(hilos.submit(() -> {
                Response respuesta = consulta(transporte, texto);
                return respuesta.error() == null && texto.equals(respuesta.result());
            }));
        }
        for (Future<Boolean> resultado : resultados) {
            assertTrue(resultado.get(10, TimeUnit.SECONDS), "una respuesta llegó a quien no la pidió");
        }
        hilos.shutdown();
    }

    @Test
    void unaPeticionLentaDaTimeoutYLaSesionQuedaCerrada() {
        SocketTransport transporte = transporte(500);
        login(transporte, "ok");
        servidor.respondiendo(peticion -> {
            Thread.sleep(2_000);
            return Response.success(peticion.id(), null);
        });

        assertError("TIMEOUT", consulta(transporte, "lenta"));
        assertError("NETWORK", consulta(transporte, "otra"));
        servidor.respondiendo(peticion -> Response.success(peticion.id(), null));
        assertNull(login(transporte, "ok").error());
        assertNull(consulta(transporte, "de nuevo").error());
    }

    @Test
    void cerrarElTransporteDespiertaUnaPeticionPendiente() throws Exception {
        SocketTransport transporte = transporte(30_000);
        login(transporte, "ok");
        CountDownLatch recibida = new CountDownLatch(1);
        servidor.respondiendo(peticion -> {
            recibida.countDown();
            Thread.sleep(5_000);
            return Response.success(peticion.id(), null);
        });
        AtomicReference<String> resultado = new AtomicReference<>();
        Thread pendiente = new Thread(() -> resultado.set(codigo(consulta(transporte, "pendiente"))));
        pendiente.start();
        assertTrue(recibida.await(3, TimeUnit.SECONDS));

        long inicio = System.currentTimeMillis();
        transporte.close();
        pendiente.join(3_000);

        assertTrue(!pendiente.isAlive(), "la petición debía despertar al cerrar");
        assertEquals("NETWORK", resultado.get());
        assertTrue(System.currentTimeMillis() - inicio < 2_000);
    }

    @Test
    void cerrarEsIdempotenteYDespuesTodoFallaConNetwork() {
        SocketTransport transporte = transporte();
        login(transporte, "ok");

        transporte.close();
        transporte.close();

        assertError("NETWORK", consulta(transporte, "x"));
        assertError("NETWORK", login(transporte, "ok"));
    }

    // ---------- cuando algo sale mal en la red ----------

    @Test
    void sinServidorElLoginFallaConNetworkYRapido() throws Exception {
        int puertoLibre;
        try (ServerSocket reservado = new ServerSocket(0)) {
            puertoLibre = reservado.getLocalPort();
        }                                                  // se cierra: nadie escucha en ese puerto
        SocketTransport transporte = new SocketTransport("127.0.0.1", puertoLibre, 2_000, 5_000);
        transportes.add(transporte);

        long inicio = System.currentTimeMillis();
        Response respuesta = login(transporte, "ok");

        assertError("NETWORK", respuesta);
        assertTrue(System.currentTimeMillis() - inicio < 3_000);
    }

    @Test
    void siElServidorCortaLaConexionAMitadDeUnaPeticionSeRespondeConNetwork() {
        SocketTransport transporte = transporte();
        login(transporte, "ok");
        servidor.respondiendo(peticion -> null);          // null = cortar la conexión

        assertError("NETWORK", consulta(transporte, "x"));
        assertError("NETWORK", consulta(transporte, "y"));
    }

    @Test
    void siSeCaeElCanalDeAlertasSeCierraTodaLaSesion() throws Exception {
        SocketTransport transporte = transporte();
        login(transporte, "ok");

        servidor.cerrarCanalesDeAlertas();

        assertTrue(esperarHasta(() -> "NETWORK".equals(codigo(consulta(transporte, "x"))), 3_000),
                "al caerse el canal de alertas, el de preguntas también debía cerrarse");
    }

    @Test
    void unaRespuestaConOtroIdEsUnErrorDeProtocoloYCierraLaSesion() {
        SocketTransport transporte = transporte();
        login(transporte, "ok");
        servidor.respondiendo(peticion -> Response.success(UUID.randomUUID(), null));

        assertError("PROTOCOL_ERROR", consulta(transporte, "x"));
        assertError("NETWORK", consulta(transporte, "y"));
    }

    @Test
    void unObjetoInesperadoDelServidorEsUnErrorDeProtocolo() {
        SocketTransport transporte = transporte();
        login(transporte, "ok");
        servidor.respondiendo(peticion -> "esto no es una Response");

        assertError("PROTOCOL_ERROR", consulta(transporte, "x"));
    }

    @Test
    void siElServidorRechazaElSaludoElLoginFalla() {
        servidor.rechazarElSaludo(true);
        SocketTransport transporte = transporte();

        assertError("NETWORK", login(transporte, "ok"));
    }

    @Test
    void siElServidorRechazaElCanalDeAlertasElLoginFallaYNoQuedaNingunaSesion() throws Exception {
        servidor.rechazarElCanalDeAlertas(true);
        SocketTransport transporte = transporte();

        assertError("NETWORK", login(transporte, "ok"));

        assertTrue(esperarHasta(() -> servidor.sesionesActivas() == 0, 3000));
        assertError("NETWORK", consulta(transporte, "x"));
    }
}