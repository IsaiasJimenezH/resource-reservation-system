package proyecto.server;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import proyecto.logic.Categoria;
import proyecto.logic.EstadoReserva;
import proyecto.logic.Funcionario;
import proyecto.logic.Reserva;
import proyecto.protocol.Connected;
import proyecto.protocol.Operation;
import proyecto.protocol.Request;
import proyecto.protocol.ReservaCreada;
import proyecto.protocol.Response;

import java.io.IOException;
import java.net.Socket;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Prueba de integración del servidor: un Server de verdad, en un puerto libre, con clientes
 * conectados por sockets reales. Solo el ReservaService es de mentira (sin base de datos).
 */
@Timeout(60)
class ServerIT {

    private final Map<String, Funcionario> usuarios = new HashMap<>();
    private final List<ClienteDePrueba> clientes = new CopyOnWriteArrayList<>();

    private ServicioFalso servicio;
    private Server server;
    private int puerto;

    @BeforeEach
    void arrancarServidor() throws Exception {
        for (String id : List.of("ana", "luis", "eva", "marta", "pedro")) {
            usuarios.put(id, new Funcionario(id, id, "1111"));
        }
        servicio = new ServicioFalso()
                .cuando("login", argumentos -> {
                    Funcionario usuario = usuarios.get((String) argumentos[0]);
                    if (usuario == null || !"ok".equals(argumentos[1])) throw new Exception("ID o clave incorrectos");
                    return usuario;
                })
                .cuando("getCategorias", argumentos -> new ArrayList<Categoria>())
                .cuando("reservar", argumentos -> reservaDe((Funcionario) argumentos[0], (String) argumentos[1]));
        server = new Server(0, servicio.servicio());   // puerto 0 = el sistema elige uno libre
        server.start();
        puerto = server.getPort();
    }

    @AfterEach
    void apagarTodo() {
        clientes.forEach(ClienteDePrueba::close);
        server.close();
    }

    // ---------- ayudas ----------

    private static Reserva reservaDe(Funcionario dueno, String actividad) {
        return new Reserva("R-" + actividad.hashCode(), dueno, actividad, LocalDate.of(2030, 1, 1),
                LocalTime.of(8, 0), LocalTime.of(9, 0), new ArrayList<>(), EstadoReserva.ACTIVA);
    }

    private static Request pedirReserva(String actividad) {
        return new Request(Operation.RESERVAR, new Funcionario("x", "x", "1"), actividad, LocalDate.of(2030, 1, 1),
                LocalTime.of(8, 0), LocalTime.of(9, 0), new ArrayList<>(List.of(new Categoria())));
    }

    /** Conecta, hace login y deja la sesión completa: SYNC + canal de alertas. */
    private ClienteDePrueba sesionCompleta(String id) throws Exception {
        ClienteDePrueba cliente = sesionSinAlertas(id);
        assertNull(cliente.unirAlertas().error());
        return cliente;
    }

    /** Conecta y hace login, pero todavía no abre el canal de alertas. */
    private ClienteDePrueba sesionSinAlertas(String id) throws Exception {
        ClienteDePrueba cliente = ClienteDePrueba.conectar(puerto);
        clientes.add(cliente);
        assertNull(cliente.login(id, "ok").error());
        return cliente;
    }

    private static boolean esperarHasta(BooleanSupplier condicion, int maxMs) throws InterruptedException {
        long limite = System.currentTimeMillis() + maxMs;
        while (!condicion.getAsBoolean()) {
            if (System.currentTimeMillis() > limite) return false;
            Thread.sleep(20);
        }
        return true;
    }

    // ---------- conexión y sesión ----------

    @Test
    void elSaludoSyncDevuelveUnSidDistintoParaCadaSesion() throws Exception {
        ClienteDePrueba uno = ClienteDePrueba.conectar(puerto);
        ClienteDePrueba otro = ClienteDePrueba.conectar(puerto);
        clientes.add(uno);
        clientes.add(otro);

        assertNotNull(uno.sid());
        assertFalse(uno.sid().equals(otro.sid()));
    }

    @Test
    void loginYUnionDelCanalDeAlertasDejanLaSesionLista() throws Exception {
        ClienteDePrueba ana = sesionCompleta("ana");

        Response respuesta = ana.llamar(new Request(Operation.GET_CATEGORIAS));

        assertNull(respuesta.error());
    }

    @Test
    void unLoginIncorrectoNoDejaAbrirElCanalDeAlertas() throws Exception {
        ClienteDePrueba cliente = ClienteDePrueba.conectar(puerto);
        clientes.add(cliente);

        Response login = cliente.login("ana", "mal");
        Connected union = cliente.unirAlertas();

        assertEquals("AUTH", login.error().code());
        assertNotNull(union.error());
    }

    @Test
    void unSidDesconocidoSeRechaza() throws Exception {
        Connected respuesta = ClienteDePrueba.intentarUnirAlertas(puerto, "sid-que-no-existe");

        assertNotNull(respuesta.error());
        assertNull(respuesta.sid());
    }

    @Test
    void unaSesionSinLoginNoPuedeUnirElCanalDeAlertas() throws Exception {
        ClienteDePrueba sinLogin = ClienteDePrueba.conectar(puerto);
        clientes.add(sinLogin);

        Connected respuesta = ClienteDePrueba.intentarUnirAlertas(puerto, sinLogin.sid());

        assertNotNull(respuesta.error());
    }

    @Test
    void unSegundoCanalDeAlertasSeRechazaYLaSesionSigueFuncionando() throws Exception {
        ClienteDePrueba ana = sesionCompleta("ana");

        Connected intruso = ClienteDePrueba.intentarUnirAlertas(puerto, ana.sid());

        assertNotNull(intruso.error());
        assertNull(ana.llamar(new Request(Operation.GET_CATEGORIAS)).error());
    }

    @Test
    void sinElCanalDeAlertasLasOperacionesSeRechazan() throws Exception {
        ClienteDePrueba ana = sesionSinAlertas("ana");

        Response respuesta = ana.llamar(new Request(Operation.GET_CATEGORIAS));

        assertEquals("AUTH", respuesta.error().code());
        assertEquals(0, servicio.llamadasA("getCategorias"));
    }

    @Test
    void unSegundoLoginCierraLaSesion() throws Exception {
        ClienteDePrueba ana = sesionCompleta("ana");

        Response segundo = ana.login("ana", "ok");

        assertEquals("FORBIDDEN", segundo.error().code());
        assertTrue(ana.sync().elServidorLoCerro());
    }

    @Test
    void cincoLoginsFallidosCierranLaConexion() throws Exception {
        ClienteDePrueba cliente = ClienteDePrueba.conectar(puerto);
        clientes.add(cliente);

        for (int intento = 1; intento <= 5; intento++) {
            assertEquals("AUTH", cliente.login("ana", "mal").error().code());
        }

        assertTrue(cliente.sync().elServidorLoCerro());
    }

    // ---------- alertas ----------

    @Test
    void laReservaDeUnoLlegaALosDemasPeroNoAlCreador() throws Exception {
        ClienteDePrueba ana = sesionCompleta("ana");
        ClienteDePrueba luis = sesionCompleta("luis");
        ClienteDePrueba eva = sesionCompleta("eva");

        Response respuesta = ana.llamar(pedirReserva("Reunión"));

        assertNull(respuesta.error());
        ReservaCreada paraLuis = luis.esperarAlerta();
        ReservaCreada paraEva = eva.esperarAlerta();
        assertNotNull(paraLuis);
        assertNotNull(paraEva);
        assertEquals("Reunión", paraLuis.reserva().getActividad());
        assertEquals("ana", paraLuis.reserva().getFuncionario().getId());
        assertEquals(paraLuis.eventId(), paraEva.eventId());
        assertTrue(ana.noLlegaNingunaAlerta(400), "el creador no debe recibir su propia alerta");
    }

    @Test
    void lasAlertasLlegaranEnElOrdenEnQueSeCrearon() throws Exception {
        ClienteDePrueba ana = sesionCompleta("ana");
        ClienteDePrueba luis = sesionCompleta("luis");

        for (String actividad : List.of("primera", "segunda", "tercera")) {
            assertNull(ana.llamar(pedirReserva(actividad)).error());
        }

        assertEquals("primera", luis.esperarAlerta().reserva().getActividad());
        assertEquals("segunda", luis.esperarAlerta().reserva().getActividad());
        assertEquals("tercera", luis.esperarAlerta().reserva().getActividad());
    }

    @Test
    void siLaReservaFallaNoSeAvisaANadie() throws Exception {
        servicio.cuando("reservar", argumentos -> { throw new Exception("Recurso ocupado"); });
        ClienteDePrueba ana = sesionCompleta("ana");
        ClienteDePrueba luis = sesionCompleta("luis");

        Response respuesta = ana.llamar(pedirReserva("Reunión"));

        assertNotNull(respuesta.error());
        assertTrue(luis.noLlegaNingunaAlerta(400));
    }

    @Test
    void unaRespuestaSyncYUnaAlertaAsyncNoSeMezclan() throws Exception {
        ClienteDePrueba ana = sesionCompleta("ana");
        ClienteDePrueba luis = sesionCompleta("luis");

        ana.llamar(pedirReserva("Reunión"));
        Response consulta = luis.llamar(new Request(Operation.GET_CATEGORIAS)); // por SYNC
        ReservaCreada alerta = luis.esperarAlerta();                            // por ASYNC

        assertNull(consulta.error());
        assertNotNull(alerta);
    }

    @Test
    void unClienteQueNoLeeSusAlertasNoBloqueaANadie() throws Exception {
        ClienteDePrueba ana = sesionCompleta("ana");
        sesionCompleta("luis");                      // luis nunca lee sus alertas
        ClienteDePrueba eva = sesionCompleta("eva");
        String actividadGrande = "x".repeat(100_000);
        servicio.cuando("reservar", argumentos -> reservaDe((Funcionario) argumentos[0], actividadGrande));

        AtomicInteger recibidasPorEva = new AtomicInteger();
        Thread lectorDeEva = new Thread(() -> {
            try {
                while (true) {
                    eva.alertas().recibir();
                    recibidasPorEva.incrementAndGet();
                }
            } catch (Exception terminado) {
                // fin de la prueba
            }
        });
        lectorDeEva.setDaemon(true);
        lectorDeEva.start();

        for (int i = 0; i < 200; i++) {
            assertNull(ana.llamar(pedirReserva("n" + i)).error());   // ana nunca se queda esperando
        }

        assertTrue(esperarHasta(() -> recibidasPorEva.get() == 200, 15_000),
                "eva debía recibir las 200 alertas, recibió " + recibidasPorEva.get());
    }

    // ---------- varios usuarios a la vez ----------

    @Test
    void variosUsuariosTrabajanALaVezSinCruzarseLasRespuestas() throws Exception {
        List<String> ids = List.of("ana", "luis", "eva", "marta", "pedro");
        List<ClienteDePrueba> sesiones = new ArrayList<>();
        for (String id : ids) sesiones.add(sesionCompleta(id));
        List<String> errores = new CopyOnWriteArrayList<>();

        List<Thread> hilos = new ArrayList<>();
        for (int i = 0; i < sesiones.size(); i++) {
            ClienteDePrueba sesion = sesiones.get(i);
            String id = ids.get(i);
            Thread hilo = new Thread(() -> {
                try {
                    for (int n = 0; n < 20; n++) {
                        String actividad = id + "-" + n;
                        Response respuesta = sesion.llamar(pedirReserva(actividad));
                        Reserva reserva = (Reserva) respuesta.result();
                        if (respuesta.error() != null || !actividad.equals(reserva.getActividad())
                                || !id.equals(reserva.getFuncionario().getId())) {
                            errores.add("respuesta cruzada para " + actividad);
                        }
                    }
                } catch (Exception e) {
                    errores.add(id + ": " + e);
                }
            });
            hilos.add(hilo);
            hilo.start();
        }
        for (Thread hilo : hilos) hilo.join();

        assertTrue(errores.isEmpty(), errores.toString());
        assertEquals(100, servicio.llamadasA("reservar"));
    }

    // ---------- cierres y mensajes inválidos ----------

    @Test
    void cerrarElCanalDeAlertasCierraTambienElDePreguntas() throws Exception {
        ClienteDePrueba ana = sesionCompleta("ana");

        ana.alertas().close();

        assertTrue(ana.sync().elServidorLoCerro());
    }

    @Test
    void cerrarElCanalDePreguntasCierraTambienElDeAlertas() throws Exception {
        ClienteDePrueba ana = sesionCompleta("ana");

        ana.sync().close();

        assertTrue(ana.alertas().elServidorLoCerro());
    }

    @Test
    void unObjetoDeTipoIncorrectoPorSyncCierraLaSesion() throws Exception {
        ClienteDePrueba cliente = ClienteDePrueba.conectar(puerto);
        clientes.add(cliente);

        cliente.sync().enviar("esto no es un Request");

        assertTrue(cliente.sync().elServidorLoCerro());
    }

    @Test
    void siElPrimerMensajeNoEsConnectSeCierraElSocket() throws Exception {
        try (ClienteDePrueba.Canal canal = ClienteDePrueba.Canal.abrir(puerto)) {
            canal.enviar(new Request(Operation.GET_CATEGORIAS));

            assertTrue(canal.elServidorLoCerro());
        }
    }

    @Test
    void alCerrarElServidorSeCierranLasSesionesYYaNoAceptaConexiones() throws Exception {
        ClienteDePrueba ana = sesionCompleta("ana");

        server.close();

        assertTrue(ana.sync().elServidorLoCerro());
        assertThrows(IOException.class, () -> new Socket("127.0.0.1", puerto).close());
    }
}