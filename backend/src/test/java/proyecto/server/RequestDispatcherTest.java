package proyecto.server;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import proyecto.logic.Categoria;
import proyecto.logic.EstadoReserva;
import proyecto.logic.Funcionario;
import proyecto.logic.Reserva;
import proyecto.logic.Rol;
import proyecto.logic.ServiceException;
import proyecto.logic.Usuario;
import proyecto.protocol.Operation;
import proyecto.protocol.Request;
import proyecto.protocol.Response;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RequestDispatcherTest {

    private final Funcionario ana = new Funcionario("ana", "Ana", "1111");
    private final Funcionario luis = new Funcionario("luis", "Luis", "2222");
    private final Usuario admin = new Usuario("admin", "x", Rol.ADMINISTRADOR);

    private ServicioFalso servicio;
    private List<String> avisos;          // "usuario:reserva" por cada aviso que pidió el dispatcher
    private RequestDispatcher dispatcher;

    @BeforeEach
    void preparar() {
        servicio = new ServicioFalso();
        avisos = new ArrayList<>();
        dispatcher = new RequestDispatcher(servicio.servicio(),
                (usuario, reserva) -> avisos.add(usuario.getId() + ":" + reserva.getId()));
    }

    // ---------- ayudas ----------

    private static Reserva reservaDe(String id, Funcionario dueno) {
        return new Reserva(id, dueno, "Actividad", LocalDate.of(2030, 1, 1), LocalTime.of(8, 0),
                LocalTime.of(9, 0), new ArrayList<>(), EstadoReserva.ACTIVA);
    }

    /** Una petición RESERVAR; "quien" es el funcionario que viene escrito DENTRO del mensaje. */
    private static Request pedirReserva(Funcionario quien) {
        return new Request(Operation.RESERVAR, quien, "Reunión", LocalDate.of(2030, 1, 1),
                LocalTime.of(8, 0), LocalTime.of(9, 0), new ArrayList<>(List.of(new Categoria())));
    }

    private static void assertError(String codigo, Response respuesta) {
        assertNotNull(respuesta.error(), "se esperaba un error " + codigo);
        assertEquals(codigo, respuesta.error().code());
    }

    // ---------- login ----------

    @Test
    void sinLoginNoSePermiteNada() {
        Response respuesta = dispatcher.handle(null, new Request(Operation.GET_CATEGORIAS));

        assertError("AUTH", respuesta);
        assertEquals(0, servicio.llamadasA("getCategorias"));
    }

    @Test
    void loginCorrectoDevuelveElUsuario() {
        servicio.cuando("login", argumentos -> ana);

        Response respuesta = dispatcher.handle(null, new Request(Operation.LOGIN, "ana", "ok"));

        assertNull(respuesta.error());
        assertEquals("ana", ((Usuario) respuesta.result()).getId());
    }

    @Test
    void loginIncorrectoDevuelveAuthConElMensajeDelServicio() {
        servicio.cuando("login", argumentos -> { throw new Exception("ID o clave incorrectos"); });

        Response respuesta = dispatcher.handle(null, new Request(Operation.LOGIN, "ana", "mal"));

        assertError("AUTH", respuesta);
        assertEquals("ID o clave incorrectos", respuesta.error().message());
    }

    @Test
    void unSegundoLoginEnLaMismaSesionSeRechaza() {
        Response respuesta = dispatcher.handle(ana, new Request(Operation.LOGIN, "ana", "ok"));

        assertError("FORBIDDEN", respuesta);
        assertEquals(0, servicio.llamadasA("login"));
    }

    // ---------- permisos por rol ----------

    @Test
    void unFuncionarioNoPuedeHacerLoDelAdministrador() {
        Response borrar = dispatcher.handle(ana, new Request(Operation.BORRAR_CATEGORIA, new Categoria()));
        Response buscar = dispatcher.handle(ana, new Request(Operation.BUSCAR_FUNCIONARIOS, "a", "b"));

        assertError("FORBIDDEN", borrar);
        assertError("FORBIDDEN", buscar);
        assertEquals(0, servicio.llamadasA("borrarCategoria"));
        assertEquals(0, servicio.llamadasA("buscarFuncionarios"));
    }

    @Test
    void elAdministradorSiPuedeHacerLoDelAdministrador() {
        servicio.cuando("buscarFuncionarios", argumentos -> new ArrayList<>(List.of(ana)));

        Response respuesta = dispatcher.handle(admin, new Request(Operation.BUSCAR_FUNCIONARIOS, "a", "b"));

        assertNull(respuesta.error());
        assertEquals(1, ((List<?>) respuesta.result()).size());
    }

    @Test
    void elAdministradorNoPuedeReservar() {
        Response respuesta = dispatcher.handle(admin, pedirReserva(ana));

        assertError("FORBIDDEN", respuesta);
        assertEquals(0, servicio.llamadasA("reservar"));
    }

    @Test
    void cualquierUsuarioConSesionPuedeConsultarCategorias() {
        servicio.cuando("getCategorias", argumentos -> new ArrayList<Categoria>());

        assertNull(dispatcher.handle(ana, new Request(Operation.GET_CATEGORIAS)).error());
        assertNull(dispatcher.handle(admin, new Request(Operation.GET_CATEGORIAS)).error());
    }

    // ---------- identidad: siempre la de la sesión ----------

    @Test
    void reservarUsaAlFuncionarioDeLaSesionYNoAlDelMensaje() {
        servicio.cuando("reservar", argumentos -> reservaDe("R1", (Funcionario) argumentos[0]));

        // la sesión es de ana, pero el mensaje dice que es luis
        Response respuesta = dispatcher.handle(ana, pedirReserva(luis));

        assertNull(respuesta.error());
        Funcionario recibido = (Funcionario) servicio.ultimaLlamadaA("reservar")[0];
        assertEquals("ana", recibido.getId());
    }

    @Test
    void soloSePuedeCambiarLaPropiaClave() {
        servicio.cuando("changePassword", argumentos -> null);

        Response ajena = dispatcher.handle(ana, new Request(Operation.CHANGE_PASSWORD, luis, "a", "b"));
        Response propia = dispatcher.handle(ana, new Request(Operation.CHANGE_PASSWORD, ana, "a", "b"));

        assertError("FORBIDDEN", ajena);
        assertNull(propia.error());
        assertEquals(1, servicio.llamadasA("changePassword"));
    }

    // ---------- lo que ve cada rol ----------

    @Test
    void unFuncionarioSoloVeSusReservasYElAdministradorVeTodas() {
        servicio.cuando("getReservas", argumentos -> new ArrayList<>(List.of(reservaDe("R1", ana), reservaDe("R2", luis))));

        List<?> deAna = (List<?>) dispatcher.handle(ana, new Request(Operation.GET_RESERVAS)).result();
        List<?> deAdmin = (List<?>) dispatcher.handle(admin, new Request(Operation.GET_RESERVAS)).result();

        assertEquals(1, deAna.size());
        assertEquals("R1", ((Reserva) deAna.get(0)).getId());
        assertEquals(2, deAdmin.size());
    }

    @Test
    void unFuncionarioSoloVeSuPropioRegistro() {
        servicio.cuando("getFuncionarios", argumentos -> new ArrayList<>(List.of(ana, luis)));

        List<?> deAna = (List<?>) dispatcher.handle(ana, new Request(Operation.GET_FUNCIONARIOS)).result();

        assertEquals(1, deAna.size());
        assertEquals("ana", ((Funcionario) deAna.get(0)).getId());
    }

    // ---------- aviso a los demás usuarios ----------

    @Test
    void despuesDeReservarSeAvisaConLaReservaGuardada() {
        servicio.cuando("reservar", argumentos -> reservaDe("R7", (Funcionario) argumentos[0]));

        dispatcher.handle(ana, pedirReserva(ana));

        assertEquals(List.of("ana:R7"), avisos);
    }

    @Test
    void siReservarFallaNoSeAvisaANadie() {
        servicio.cuando("reservar", argumentos -> { throw new Exception("Recurso ocupado"); });

        Response respuesta = dispatcher.handle(ana, pedirReserva(ana));

        assertNotNull(respuesta.error());
        assertTrue(avisos.isEmpty());
    }

    @Test
    void unFalloAlAvisarNoCambiaLaRespuestaDelUsuario() {
        servicio.cuando("reservar", argumentos -> reservaDe("R8", (Funcionario) argumentos[0]));
        RequestDispatcher conAvisoRoto = new RequestDispatcher(servicio.servicio(),
                (usuario, reserva) -> { throw new RuntimeException("no se pudo avisar"); });

        Response respuesta = conAvisoRoto.handle(ana, pedirReserva(ana));

        assertNull(respuesta.error());
        assertEquals("R8", ((Reserva) respuesta.result()).getId());
    }

    // ---------- validación y errores ----------

    @Test
    void unaListaConElementosDeOtroTipoSeRechaza() {
        Request peticion = new Request(Operation.RESERVAR, ana, "Reunión", LocalDate.of(2030, 1, 1),
                LocalTime.of(8, 0), LocalTime.of(9, 0), new ArrayList<>(Arrays.asList("no soy una categoria")));

        Response respuesta = dispatcher.handle(ana, peticion);

        assertError("VALIDATION", respuesta);
        assertEquals(0, servicio.llamadasA("reservar"));
    }

    @Test
    void unErrorDeNegocioDelServicioSeConvierteEnValidation() {
        servicio.cuando("reservar", argumentos -> { throw new Exception("La fecha ya pasó"); });

        Response respuesta = dispatcher.handle(ana, pedirReserva(ana));

        assertError("VALIDATION", respuesta);
        assertEquals("La fecha ya pasó", respuesta.error().message());
    }

    @Test
    void unaServiceExceptionConservaSuCodigo() {
        servicio.cuando("reservar", argumentos -> { throw new ServiceException("CONFLICT", "Recurso ocupado"); });

        Response respuesta = dispatcher.handle(ana, pedirReserva(ana));

        assertError("CONFLICT", respuesta);
        assertEquals("Recurso ocupado", respuesta.error().message());
    }

    @Test
    void unErrorInesperadoNoRevelaDetallesInternos() {
        servicio.cuando("getCategorias", argumentos -> { throw new NullPointerException("clave secreta del servidor"); });

        Response respuesta = dispatcher.handle(ana, new Request(Operation.GET_CATEGORIAS));

        assertError("INTERNAL", respuesta);
        assertFalse(respuesta.error().message().contains("secreta"));
    }
}