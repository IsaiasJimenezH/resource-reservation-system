package proyecto.logic;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import proyecto.data.Database;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import java.util.logging.Level;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;



class ServiceValidacionTest {
    private final Service service = new Service(new Database(null, "localhost", 1, "inexistente", "u", "p"));

    private static void assertCodigo(String esperado, Executable accion) {
        ServiceException error = assertThrows(ServiceException.class, accion);
        assertEquals(esperado, error.getCodigo(), error.getMessage());
    }

    @Test
    void loginExigeIdYClave() {
        assertCodigo("VALIDATION", () -> service.login(null, "x"));
        assertCodigo("VALIDATION", () -> service.login("  ", "x"));
        assertCodigo("VALIDATION", () -> service.login("111", null));
        assertCodigo("VALIDATION", () -> service.login("111", "   "));
    }

    @Test
    void cambioDeClaveValidaSusArgumentos() {
        Usuario usuario = new Usuario("111", null, Rol.ADMINISTRADOR);
        assertCodigo("VALIDATION", () -> service.changePassword(null, "a", "b"));
        assertCodigo("VALIDATION", () -> service.changePassword(new Usuario(null, null, Rol.ADMINISTRADOR), "a", "b"));
        assertCodigo("AUTH", () -> service.changePassword(usuario, "", "nueva"));
        assertCodigo("AUTH", () -> service.changePassword(usuario, null, "nueva"));
        assertCodigo("VALIDATION", () -> service.changePassword(usuario, "actual", "  "));
        assertCodigo("VALIDATION", () -> service.changePassword(usuario, "actual", "x".repeat(129)));
    }

    @Test
    void funcionarioRechazaDatosInvalidos() {
        assertCodigo("VALIDATION", () -> service.guardarFuncionario(null, "", "Ana", "8888-0000"));
        assertCodigo("VALIDATION", () -> service.guardarFuncionario(null, "a b", "Ana", "8888-0000"));
        assertCodigo("VALIDATION", () -> service.guardarFuncionario(null, "x".repeat(65), "Ana", "8888-0000"));
        assertCodigo("VALIDATION", () -> service.guardarFuncionario(null, "333", "  ", "8888-0000"));
        assertCodigo("VALIDATION", () -> service.guardarFuncionario(null, "333", "Ana", ""));
        assertCodigo("VALIDATION", () -> service.guardarFuncionario(null, "333", "Ana", "teléfono"));
        assertCodigo("VALIDATION", () -> service.guardarFuncionario(null, "333", "x".repeat(256), "8888-0000"));
        assertCodigo("VALIDATION", () -> service.guardarFuncionario(null, "333", "Ana", "1".repeat(31)));
    }

    @Test
    void elIdDeUnFuncionarioExistenteNoSePuedeCambiar() {
        Funcionario copia = new Funcionario("333", "Ana", "8888-0000");
        assertCodigo("VALIDATION", () -> service.guardarFuncionario(copia, "444", "Ana", "8888-0000"));
        assertCodigo("VALIDATION", () -> service.guardarFuncionario(new Funcionario(), "444", "Ana", "8888-0000"));
        assertCodigo("VALIDATION", () -> service.borrarFuncionario(null));
        assertCodigo("VALIDATION", () -> service.borrarFuncionario(new Funcionario()));
    }

    @Test
    void categoriaExigeDescripcionYSeleccion() {
        assertCodigo("VALIDATION", () -> service.guardarCategoria(null, null));
        assertCodigo("VALIDATION", () -> service.guardarCategoria(null, "   "));
        assertCodigo("VALIDATION", () -> service.guardarCategoria(null, "x".repeat(256)));
        assertCodigo("VALIDATION", () -> service.guardarCategoria(new Categoria(), "Sala"));
        assertCodigo("VALIDATION", () -> service.borrarCategoria(null));
        assertCodigo("VALIDATION", () -> service.borrarCategoria(new Categoria()));
    }

    @Test
    void recursoRechazaDatosInvalidos() {
        Categoria categoria = new Categoria("CAT-000001", "Sala");
        assertCodigo("VALIDATION", () -> service.guardarRecurso(null, "", categoria, "Sala 1"));
        assertCodigo("VALIDATION", () -> service.guardarRecurso(null, "R 1", categoria, "Sala 1"));
        assertCodigo("VALIDATION", () -> service.guardarRecurso(null, "R1", null, "Sala 1"));
        assertCodigo("VALIDATION", () -> service.guardarRecurso(null, "R1", new Categoria(), "Sala 1"));
        assertCodigo("VALIDATION", () -> service.guardarRecurso(null, "R1", categoria, " "));
        assertCodigo("VALIDATION", () -> service.guardarRecurso(null, "R1", categoria, "x".repeat(256)));
        assertCodigo("VALIDATION", () -> service.guardarRecurso(new Recurso("R1", categoria, "v"), "R2", categoria, "Sala"));
        assertCodigo("VALIDATION", () -> service.borrarRecurso(null));
        assertCodigo("VALIDATION", () -> service.borrarRecurso(new Recurso()));
    }

    @Test
    void extraerReservaExigeUnaFrase() {
        assertCodigo("VALIDATION", () -> service.extraerReserva(null));
        assertCodigo("VALIDATION", () -> service.extraerReserva("   "));
    }

    @Test
    void sinBaseDeDatosElErrorEsInternoYNoExponeDetalles() {
        Logger log = Logger.getLogger(Service.class.getName());
        Level nivel = log.getLevel();
        log.setLevel(Level.OFF);
        try {
            ServiceException error = assertThrows(ServiceException.class, () -> service.getCategorias());
            assertEquals("INTERNAL", error.getCodigo());
            assertEquals("Error al acceder a la base de datos", error.getMessage());
        } finally {
            log.setLevel(nivel);
        }
    }


    private static final Funcionario FUNCIONARIO = new Funcionario("222", "Ana", "8888-0000");
    private static final Categoria SALA = new Categoria("CAT-000001", "Sala");

    private void reservar(Funcionario f, String actividad, LocalDate fecha, LocalTime inicio, LocalTime fin,
                          List<Categoria> categorias) {
        service.reservar(f, actividad, fecha, inicio, fin, categorias);
    }

    @Test
    void reservaRechazaDatosObligatoriosFaltantes() {
        LocalDate manana = LocalDate.now().plusDays(1);
        LocalTime ocho = LocalTime.of(8, 0), nueve = LocalTime.of(9, 0);
        assertCodigo("VALIDATION", () -> reservar(null, "Reunión", manana, ocho, nueve, List.of(SALA)));
        assertCodigo("VALIDATION", () -> reservar(new Funcionario(), "Reunión", manana, ocho, nueve, List.of(SALA)));
        assertCodigo("VALIDATION", () -> reservar(FUNCIONARIO, "  ", manana, ocho, nueve, List.of(SALA)));
        assertCodigo("VALIDATION", () -> reservar(FUNCIONARIO, "x".repeat(256), manana, ocho, nueve, List.of(SALA)));
        assertCodigo("VALIDATION", () -> reservar(FUNCIONARIO, "Reunión", null, ocho, nueve, List.of(SALA)));
        assertCodigo("VALIDATION", () -> reservar(FUNCIONARIO, "Reunión", manana, null, nueve, List.of(SALA)));
        assertCodigo("VALIDATION", () -> reservar(FUNCIONARIO, "Reunión", manana, ocho, null, List.of(SALA)));
    }

    @Test
    void reservaRechazaFechasYHorariosInvalidos() {
        LocalDate manana = LocalDate.now().plusDays(1);
        assertCodigo("VALIDATION", () -> reservar(FUNCIONARIO, "Reunión", LocalDate.now().minusDays(1),
                LocalTime.of(8, 0), LocalTime.of(9, 0), List.of(SALA)));
        assertCodigo("VALIDATION", () -> reservar(FUNCIONARIO, "Reunión", manana,
                LocalTime.of(10, 0), LocalTime.of(9, 0), List.of(SALA)));
        assertCodigo("VALIDATION", () -> reservar(FUNCIONARIO, "Reunión", manana,
                LocalTime.of(9, 0), LocalTime.of(9, 0), List.of(SALA)));
        assertCodigo("VALIDATION", () -> reservar(FUNCIONARIO, "Reunión", manana,
                LocalTime.of(9, 0, 0, 800_000_000), LocalTime.of(9, 0, 0, 100_000_000), List.of(SALA)));
        // hoy, con una hora de inicio que ya pasó
        assertCodigo("VALIDATION", () -> reservar(FUNCIONARIO, "Reunión", LocalDate.now(),
                LocalTime.MIN, LocalTime.of(0, 1), List.of(SALA)));
    }

    @Test
    void reservaRechazaCategoriasVaciasNulasORepetidas() {
        LocalDate manana = LocalDate.now().plusDays(1);
        LocalTime ocho = LocalTime.of(8, 0), nueve = LocalTime.of(9, 0);
        assertCodigo("VALIDATION", () -> reservar(FUNCIONARIO, "Reunión", manana, ocho, nueve, null));
        assertCodigo("VALIDATION", () -> reservar(FUNCIONARIO, "Reunión", manana, ocho, nueve, List.of()));
        assertCodigo("VALIDATION", () -> reservar(FUNCIONARIO, "Reunión", manana, ocho, nueve,
                java.util.Arrays.asList(SALA, null)));
        assertCodigo("VALIDATION", () -> reservar(FUNCIONARIO, "Reunión", manana, ocho, nueve,
                List.of(new Categoria())));
        assertCodigo("VALIDATION", () -> reservar(FUNCIONARIO, "Reunión", manana, ocho, nueve,
                List.of(SALA, new Categoria("CAT-000001", "Otra descripción"))));
    }

    @Test
    void cancelarYConsultasValidanSusArgumentos() {
        assertCodigo("VALIDATION", () -> service.cancelarReserva(null, FUNCIONARIO));
        assertCodigo("VALIDATION", () -> service.cancelarReserva(new Reserva(), FUNCIONARIO));
        assertCodigo("VALIDATION", () -> service.actividadesSemana(null));
        assertEquals(List.of(), service.reservasDe(null));
        assertEquals(List.of(), service.reservasDe(new Funcionario()));
    }

    @Test
    void estadisticasValidanElPeriodo() {
        LocalDate hoy = LocalDate.now();
        assertCodigo("VALIDATION", () -> service.estadisticasRecursos(null, hoy));
        assertCodigo("VALIDATION", () -> service.estadisticasRecursos(hoy, null));
        assertCodigo("VALIDATION", () -> service.estadisticasRecursos(hoy, hoy.minusDays(1)));
        assertCodigo("VALIDATION", () -> service.estadisticasActividades(null, hoy));
        assertCodigo("VALIDATION", () -> service.estadisticasActividades(hoy, hoy.minusDays(1)));
    }

    @Test
    void calendarioValidaSusArgumentosYNoConsultaSinRecursos() {
        LocalDate hoy = LocalDate.now();
        assertCodigo("VALIDATION", () -> service.calendarizarRecursos(null, List.of(), List.of()));
        assertCodigo("VALIDATION", () -> service.calendarizarRecursos(hoy, null, List.of()));
        assertCodigo("VALIDATION", () -> service.calendarizarRecursos(hoy, List.of(), null));
        assertCodigo("VALIDATION", () -> service.calendarizarRecursos(hoy, List.of(new Recurso()), List.of()));
        assertCodigo("VALIDATION", () -> service.calendarizarRecursos(hoy, List.of(),
                java.util.Arrays.asList(LocalTime.of(8, 0), null)));

        assertEquals(List.of(List.of(), List.of()),
                service.calendarizarRecursos(hoy, List.of(), List.of(LocalTime.of(8, 0), LocalTime.of(9, 0))));
    }
}