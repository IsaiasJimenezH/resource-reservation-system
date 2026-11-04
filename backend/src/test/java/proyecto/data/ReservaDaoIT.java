package proyecto.data;

import org.junit.jupiter.api.Test;
import proyecto.logic.EstadoReserva;
import proyecto.logic.Recurso;
import proyecto.logic.Reserva;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReservaDaoIT extends BaseMySql {
    private static final LocalDate DIA = LocalDate.of(2030, 1, 15);

    private void escenario() throws SQLException {
        db.transaction(c -> {
            new CategoriaDao(c).insertar("CAT-000001", "Sala");
            new CategoriaDao(c).insertar("CAT-000002", "Laptop");
            new RecursoDao(c).insertar("R2", "CAT-000001", "Sala 2");
            new RecursoDao(c).insertar("R1", "CAT-000001", "Sala 1");
            new RecursoDao(c).insertar("L1", "CAT-000002", "Laptop 1");
            crearFuncionario(c, "f1");
            return null;
        });
    }

    private void reservar(String id, LocalDate fecha, LocalTime inicio, LocalTime fin, String... recursos) throws SQLException {
        db.transaction(c -> {
            ReservaDao dao = new ReservaDao(c);
            dao.insertar(id, "f1", "Reunión", fecha, inicio, fin);
            for (String recurso : recursos) dao.asignarRecurso(id, recurso);
            return null;
        });
    }

    private int contar(String tabla) throws SQLException {
        return db.read(c -> {
            try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM " + tabla)) {
                rs.next();
                return rs.getInt(1);
            }
        });
    }

    @Test
    void guardaYDevuelveLaReservaConSuFuncionarioYSusRecursos() throws Exception {
        escenario();
        reservar("RES-000001", DIA, LocalTime.of(8, 0), LocalTime.of(10, 30), "R2", "L1", "R1");
        Reserva r = db.read(c -> new ReservaDao(c).buscar("RES-000001")).orElseThrow();
        assertEquals("Reunión", r.getActividad());
        assertEquals(DIA, r.getFecha());
        assertEquals(LocalTime.of(8, 0), r.getHoraInicio());
        assertEquals(LocalTime.of(10, 30), r.getHoraFin());
        assertEquals(EstadoReserva.ACTIVA, r.getEstado());
        assertEquals("f1", r.getFuncionario().getId());
        assertEquals("Nombre f1", r.getFuncionario().getNombre());
        assertNull(r.getFuncionario().getClave());
        assertEquals(List.of("L1", "R1", "R2"), r.getRecursos().stream().map(Recurso::getId).toList());
        assertEquals("Laptop", r.getRecursos().get(0).getCategoria().getDescripcion());
        assertTrue(db.read(c -> new ReservaDao(c).buscar("RES-999999")).isEmpty());
    }

    @Test
    void siFallaLaAsignacionDeUnRecursoNoQuedaLaReservaPartida() throws Exception {
        escenario();
        assertThrows(SQLException.class, () -> db.transaction(c -> {
            long numero = new SecuenciaDao(c).siguiente("reserva");
            ReservaDao dao = new ReservaDao(c);
            dao.insertar(String.format("RES-%06d", numero), "f1", "Reunión", DIA, LocalTime.of(8, 0), LocalTime.of(9, 0));
            dao.asignarRecurso("RES-000001", "R1");        // bien
            dao.asignarRecurso("RES-000001", "NO-EXISTE"); // falla: clave foránea
            return null;
        }));
        assertEquals(0, contar("reserva"), "rollback: no debe quedar la reserva");
        assertEquals(0, contar("reserva_recurso"), "rollback: no debe quedar ninguna asignación");
        assertEquals(1L, (long) db.transaction(c -> new SecuenciaDao(c).siguiente("reserva")),
                "rollback: el número de secuencia se devuelve");
    }

    @Test
    void detectaTraslapesPeroNoLosIntervalosContiguos() throws Exception {
        escenario();
        reservar("RES-000001", DIA, LocalTime.of(8, 0), LocalTime.of(10, 0), "R1");
        List<String> candidatos = List.of("R1", "R2");
        assertEquals(Set.of("R1"), ocupados(DIA, 9, 11, candidatos), "traslape parcial");
        assertEquals(Set.of("R1"), ocupados(DIA, 8, 10, candidatos), "mismo horario");
        assertEquals(Set.of("R1"), ocupados(DIA, 7, 12, candidatos), "la nueva contiene a la existente");
        assertEquals(Set.of("R1"), ocupados(DIA, 8, 9, candidatos), "la nueva está dentro de la existente");
        assertEquals(Set.of(), ocupados(DIA, 10, 12, candidatos), "contigua después");
        assertEquals(Set.of(), ocupados(DIA, 6, 8, candidatos), "contigua antes");
        assertEquals(Set.of(), ocupados(DIA.plusDays(1), 8, 10, candidatos), "otro día");
        assertEquals(Set.of(), ocupados(DIA, 8, 10, List.of("R2", "L1")), "otros recursos");
    }

    private Set<String> ocupados(LocalDate fecha, int desde, int hasta, List<String> recursos) throws SQLException {
        return db.read(c -> new ReservaDao(c).recursosOcupados(fecha, LocalTime.of(desde, 0), LocalTime.of(hasta, 0), recursos));
    }

    @Test
    void unaReservaCanceladaNoOcupaElRecursoYNoSeElimina() throws Exception {
        escenario();
        reservar("RES-000001", DIA, LocalTime.of(8, 0), LocalTime.of(10, 0), "R1");
        db.transaction(c -> {
            new ReservaDao(c).cancelar("RES-000001");
            return null;
        });
        assertEquals(Set.of(), ocupados(DIA, 8, 10, List.of("R1")));
        Reserva r = db.read(c -> new ReservaDao(c).buscar("RES-000001")).orElseThrow();
        assertEquals(EstadoReserva.CANCELADA, r.getEstado());
        assertEquals(1, r.getRecursos().size(), "conserva sus recursos asignados");
        assertEquals(1, contar("reserva"));
    }

    @Test
    void bloqueaSoloLosRecursosDeLasCategoriasPedidasOrdenadosPorId() throws Exception {
        escenario();
        List<Recurso> bloqueados = db.transaction(c -> new ReservaDao(c).bloquearRecursosDeCategorias(List.of("CAT-000001")));
        assertEquals(List.of("R1", "R2"), bloqueados.stream().map(Recurso::getId).toList());
        assertEquals("Sala", bloqueados.get(0).getCategoria().getDescripcion());
        assertTrue(db.transaction(c -> new ReservaDao(c).bloquearRecursosDeCategorias(List.of())).isEmpty());
    }

    @Test
    void listaPorFuncionarioYPorSemanaEnOrdenCronologico() throws Exception {
        escenario();
        reservar("RES-000001", DIA.plusDays(2), LocalTime.of(8, 0), LocalTime.of(9, 0), "R1");
        reservar("RES-000002", DIA, LocalTime.of(14, 0), LocalTime.of(15, 0), "R1");
        reservar("RES-000003", DIA, LocalTime.of(8, 0), LocalTime.of(9, 0), "R2");
        db.transaction(c -> {
            new ReservaDao(c).cancelar("RES-000003");
            return null;
        });
        assertEquals(List.of("RES-000003", "RES-000002", "RES-000001"),
                db.read(c -> new ReservaDao(c).listarDe("f1")).stream().map(Reserva::getId).toList());
        assertEquals(List.of("RES-000002"),
                db.read(c -> new ReservaDao(c).listarActivasEntre(DIA, DIA)).stream().map(Reserva::getId).toList(),
                "solo activas y con los límites inclusivos");
        assertEquals(List.of("RES-000001", "RES-000002", "RES-000003"),
                db.read(c -> new ReservaDao(c).listar()).stream().map(Reserva::getId).toList());
    }

    @Test
    void laBaseRechazaUnHorarioInvertidoAunqueFalleLaValidacionDelService() throws Exception {
        escenario();
        SQLException error = assertThrows(SQLException.class,
                () -> reservar("RES-000001", DIA, LocalTime.of(10, 0), LocalTime.of(9, 0), "R1"));
        assertEquals(3819, error.getErrorCode(), "CHECK ck_reserva_horas");
    }

    @Test
    void usaConexionesIndependientesSinCompartirEstado() throws Exception {
        escenario();
        try (Connection a = db.getConnection(); Connection b = db.getConnection()) {
            assertTrue(new ReservaDao(a).listar().isEmpty());
            assertTrue(new ReservaDao(b).listar().isEmpty());
        }
    }
}