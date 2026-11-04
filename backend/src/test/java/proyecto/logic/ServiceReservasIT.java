package proyecto.logic;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import proyecto.data.BaseMySql;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServiceReservasIT extends BaseMySql {
    private Service service;
    private Funcionario f1;
    private final LocalDate manana = LocalDate.now().plusDays(1);
    private final LocalDate pasado = LocalDate.now().plusDays(2);

    @BeforeEach
    void preparar() throws Exception {
        service = new Service(db);
        db.transaction(c -> {
            crearFuncionario(c, "222");
            return null;
        });
        f1 = service.getFuncionarios().get(0);
    }

    private static LocalTime h(int hora) {
        return LocalTime.of(hora, 0);
    }

    private static void assertCodigo(String esperado, Executable accion) {
        ServiceException error = assertThrows(ServiceException.class, accion);
        assertEquals(esperado, error.getCodigo(), error.getMessage());
    }

    private static List<String> ids(List<Reserva> reservas) {
        return reservas.stream().map(Reserva::getId).toList();
    }

    private static List<String> idsRecursos(Reserva reserva) {
        return reserva.getRecursos().stream().map(Recurso::getId).toList();
    }

    private Categoria categoria(String descripcion, String... recursos) {
        Categoria categoria = service.guardarCategoria(null, descripcion);
        for (String recurso : recursos) service.guardarRecurso(null, recurso, categoria, recurso);
        return categoria;
    }

    private int contar(String tabla) throws SQLException {
        return db.read(c -> {
            try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM " + tabla)) {
                rs.next();
                return rs.getInt(1);
            }
        });
    }

    private void reservaCruda(String id, String funcionarioId, LocalDate fecha) throws SQLException {
        db.transaction(c -> {
            ejecutar(c, "INSERT INTO reserva (id, funcionario_id, actividad, fecha, hora_inicio, hora_fin) "
                    + "VALUES (?, ?, 'Cruda', ?, '08:00:00', '09:00:00')", id, funcionarioId, fecha.toString());
            return null;
        });
    }


    @Test
    void reservaElPrimerRecursoDisponibleYListaSoloLasPropias() throws Exception {
        db.transaction(c -> {
            crearFuncionario(c, "333");
            return null;
        });
        Funcionario f2 = service.buscarFuncionarios("333", "").get(0);
        Categoria sala = categoria("Sala", "REC002", "REC001");
        Reserva reserva = service.reservar(f1, "  Reunión  ", manana, h(8), h(9), List.of(sala));
        assertEquals("RES-000001", reserva.getId());
        assertEquals("Reunión", reserva.getActividad(), "se guarda sin espacios sobrantes");
        assertEquals(List.of("REC001"), idsRecursos(reserva), "el de menor ID");
        assertEquals("Sala", reserva.getRecursos().get(0).getCategoria().getDescripcion());
        assertEquals("Nombre 222", reserva.getFuncionario().getNombre());
        assertEquals(EstadoReserva.ACTIVA, reserva.getEstado());
        assertEquals(List.of("RES-000001"), ids(service.reservasDe(f1)));
        assertTrue(service.reservasDe(f2).isEmpty());
        Reserva guardada = new Service(db).getReservas().get(0);
        assertEquals("Reunión", guardada.getActividad());
        assertEquals(manana, guardada.getFecha());
        assertEquals(h(8), guardada.getHoraInicio());
    }

    @Test
    void usaElSiguienteRecursoLibreCuandoElPrimeroEstaOcupado() {
        Categoria sala = categoria("Sala", "REC001", "REC002");
        assertEquals(List.of("REC001"), idsRecursos(service.reservar(f1, "A", manana, h(8), h(10), List.of(sala))));
        assertEquals(List.of("REC002"), idsRecursos(service.reservar(f1, "B", manana, h(9), h(11), List.of(sala))));
        ServiceException error = assertThrows(ServiceException.class,
                () -> service.reservar(f1, "C", manana, h(9), h(11), List.of(sala)));
        assertEquals("CONFLICT", error.getCodigo());
        assertTrue(error.getMessage().contains("Sala"));
    }

    @Test
    void impideTraslapesYPermiteReutilizarUnRecursoCancelado() {
        Categoria sala = categoria("Sala de juntas", "REC001");
        Reserva primera = service.reservar(f1, "Primera", pasado, h(8), h(10), List.of(sala));
        ServiceException error = assertThrows(ServiceException.class,
                () -> service.reservar(f1, "Traslapada", pasado, h(9), h(11), List.of(sala)));
        assertEquals("CONFLICT", error.getCodigo());
        assertTrue(error.getMessage().contains("Sala de juntas"));
        service.cancelarReserva(primera, f1);
        Reserva segunda = service.reservar(f1, "Disponible", pasado, h(9), h(11), List.of(sala));
        Map<String, Reserva> guardadas = service.getReservas().stream().collect(Collectors.toMap(Reserva::getId, r -> r));
        assertEquals(EstadoReserva.CANCELADA, guardadas.get(primera.getId()).getEstado(), "se cancela, no se elimina");
        assertEquals(EstadoReserva.ACTIVA, guardadas.get(segunda.getId()).getEstado());
        assertEquals(2, guardadas.size());
    }

    @Test
    void losIntervalosContiguosNoSeTraslapan() {
        Categoria sala = categoria("Sala", "REC001");
        service.reservar(f1, "Base", manana, h(8), h(10), List.of(sala));
        service.reservar(f1, "Justo después", manana, h(10), h(12), List.of(sala));
        service.reservar(f1, "Justo antes", manana, h(7), h(8), List.of(sala));
        assertCodigo("CONFLICT", () -> service.reservar(f1, "Pisa", manana, h(9), h(11), List.of(sala)));
        service.reservar(f1, "Libre", manana, h(12), h(13), List.of(sala));
        assertEquals(4, service.getReservas().size());
    }

    @Test
    void asignaUnRecursoPorCadaCategoriaSolicitada() {
        Categoria sala = categoria("Sala", "SALA-1", "SALA-2");
        Categoria laptop = categoria("Laptop", "LAP-1");
        Reserva reserva = service.reservar(f1, "Taller", manana, h(8), h(9), List.of(sala, laptop));
        assertEquals(List.of("LAP-1", "SALA-1"), idsRecursos(reserva));
    }

    @Test
    void siFaltaUnaCategoriaNoQuedaNadaGuardadoNiSeConsumeElNumero() throws Exception {
        Categoria sala = categoria("Sala", "REC-SALA");
        Categoria laptop = categoria("Laptop", "REC-LAP");
        service.reservar(f1, "Ocupa la laptop", manana, h(8), h(10), List.of(laptop)); // RES-000001
        ServiceException error = assertThrows(ServiceException.class,
                () -> service.reservar(f1, "Pide ambas", manana, h(9), h(10), List.of(sala, laptop)));
        assertEquals("CONFLICT", error.getCodigo());
        assertTrue(error.getMessage().contains("Laptop"));
        assertTrue(!error.getMessage().contains("Sala"), "la sala sí estaba libre: " + error.getMessage());
        assertEquals(1, contar("reserva"), "no debe quedar una reserva parcial");
        assertEquals(1, contar("reserva_recurso"));
        Reserva siguiente = service.reservar(f1, "Solo la sala", manana, h(9), h(10), List.of(sala));
        assertEquals("RES-000002", siguiente.getId(), "el intento fallido no consumió número");
    }

    @Test
    void rechazaCategoriasNoRegistradasYFuncionariosInexistentes() throws Exception {
        Categoria ajena = new Categoria("CAT-AJENA", "Categoría ajena");
        ServiceException error = assertThrows(ServiceException.class,
                () -> service.reservar(f1, "Reunión", manana, h(8), h(9), List.of(ajena)));
        assertEquals("VALIDATION", error.getCodigo());
        assertTrue(error.getMessage().contains("no registrada"));
        Categoria sala = categoria("Sala", "REC001");
        assertCodigo("NOT_FOUND", () -> service.reservar(new Funcionario("fantasma", "x", "1"), "Reunión",
                manana, h(8), h(9), List.of(sala)));
        assertEquals(0, contar("reserva"));
    }

    @Test
    void laReservaSeGuardaConLosDatosDeMySqlYNoConLosDeLaCopia() {
        Categoria sala = categoria("Sala", "REC001");
        Funcionario copiaFalsa = new Funcionario("222", "Nombre inventado", "0000");
        Categoria categoriaFalsa = new Categoria(sala.getId(), "Descripción inventada");
        Reserva reserva = service.reservar(copiaFalsa, "Reunión", manana, h(8), h(9), List.of(categoriaFalsa));
        assertEquals("Nombre 222", reserva.getFuncionario().getNombre());
        assertEquals("Sala", reserva.getRecursos().get(0).getCategoria().getDescripcion());
    }


    @Test
    void cancelaReservaPersistidaYNoConfiaEnLosDatosDeLaCopia() {
        Categoria sala = categoria("Sala", "R1");
        Reserva original = service.reservar(f1, "Reunión", pasado, h(8), h(9), List.of(sala));
        Reserva copia = new Reserva();
        copia.setId(original.getId());
        copia.setFuncionario(new Funcionario("otro", "Otro", "0000"));
        assertCodigo("FORBIDDEN", () -> service.cancelarReserva(copia, copia.getFuncionario()));
        assertEquals(EstadoReserva.ACTIVA, service.getReservas().get(0).getEstado());
        service.cancelarReserva(copia, new Funcionario(f1.getId(), "Copia", "0000"));
        assertEquals(EstadoReserva.CANCELADA, new Service(db).getReservas().get(0).getEstado());
    }

    @Test
    void aplicaLasReglasDeCancelacion() throws Exception {
        db.transaction(c -> {
            crearFuncionario(c, "333");
            return null;
        });
        Categoria sala = categoria("Sala", "R1");
        Reserva futura = service.reservar(f1, "Futura", pasado, h(8), h(9), List.of(sala));
        Funcionario otro = service.buscarFuncionarios("333", "").get(0);
        assertCodigo("FORBIDDEN", () -> service.cancelarReserva(futura, otro));
        assertCodigo("FORBIDDEN", () -> service.cancelarReserva(futura, null));
        service.cancelarReserva(futura, f1);
        assertCodigo("CONFLICT", () -> service.cancelarReserva(futura, f1)); // ya cancelada
        assertCodigo("NOT_FOUND", () -> service.cancelarReserva(new Reserva("RES-999999", f1, "x", manana, h(8), h(9),
                List.of(), EstadoReserva.ACTIVA), f1));

        reservaCruda("RES-900001", "222", LocalDate.now());
        reservaCruda("RES-900002", "222", LocalDate.now().minusDays(3));
        Reserva hoy = new Reserva();
        hoy.setId("RES-900001");
        Reserva antigua = new Reserva();
        antigua.setId("RES-900002");
        assertCodigo("VALIDATION", () -> service.cancelarReserva(hoy, f1));
        assertCodigo("VALIDATION", () -> service.cancelarReserva(antigua, f1));
        assertEquals(2, service.getReservas().stream().filter(r -> r.getEstado() == EstadoReserva.ACTIVA).count(),
                "las que no se pudieron cancelar siguen activas");
    }


    @Test
    void listaSoloLasActividadesActivasDeLaSemanaDeLunesADomingo() {
        Categoria categoria = categoria("Sala", "REC-SEMANA");
        LocalDate miercoles = LocalDate.now().plusWeeks(2).with(DayOfWeek.WEDNESDAY);
        LocalDate lunes = miercoles.with(DayOfWeek.MONDAY);
        Reserva delMiercoles = service.reservar(f1, "Charla técnica", miercoles, h(8), h(10), List.of(categoria));
        Reserva cancelada = service.reservar(f1, "Cancelada", miercoles.plusDays(1), h(11), h(12), List.of(categoria));
        service.cancelarReserva(cancelada, f1);
        Reserva delLunes = service.reservar(f1, "Lunes", lunes, h(8), h(9), List.of(categoria));
        Reserva delDomingo = service.reservar(f1, "Domingo", lunes.plusDays(6), h(8), h(9), List.of(categoria));
        service.reservar(f1, "Semana siguiente", lunes.plusDays(7), h(8), h(9), List.of(categoria));
        service.reservar(f1, "Semana anterior", lunes.minusDays(1), h(8), h(9), List.of(categoria));
        assertEquals(List.of(delLunes.getId(), delMiercoles.getId(), delDomingo.getId()),
                ids(service.actividadesSemana(miercoles)), "activas, lunes a domingo, en orden cronológico");
        assertEquals(ids(service.actividadesSemana(lunes)), ids(service.actividadesSemana(lunes.plusDays(6))));
    }


    @Test
    void calculaEstadisticasDeRecursosPorCategoriaYDeActividadesPorSemana() {
        Categoria sala = categoria("Sala", "SALA-1", "SALA-2");
        Categoria laptop = categoria("Laptop", "LAP-1");
        categoria("Proyector sin reservas");
        LocalDate lunes = LocalDate.now().plusWeeks(3).with(DayOfWeek.MONDAY);
        service.reservar(f1, "Reunión", lunes, h(8), h(9), List.of(sala, laptop));
        Reserva cancelada = service.reservar(f1, "Cancelada", lunes.plusDays(1), h(10), h(11), List.of(sala));
        service.cancelarReserva(cancelada, f1);
        service.reservar(f1, "Martes", lunes.plusDays(2), h(8), h(9), List.of(sala));
        service.reservar(f1, "Semana 2", lunes.plusDays(8), h(8), h(9), List.of(laptop));

        Map<String, Integer> recursos = service.estadisticasRecursos(lunes, lunes.plusDays(13));
        assertEquals(List.of("Laptop", "Sala"), new ArrayList<>(recursos.keySet()), "orden alfabético");
        assertEquals(2, recursos.get("Laptop"));
        assertEquals(2, recursos.get("Sala"), "la cancelada no cuenta");
        assertTrue(!recursos.containsKey("Proyector sin reservas"));

        Map<String, Integer> actividades = service.estadisticasActividades(lunes, lunes.plusDays(13));
        assertEquals(List.of(lunes.toString(), lunes.plusDays(7).toString()), new ArrayList<>(actividades.keySet()));
        assertEquals(List.of(2, 1), new ArrayList<>(actividades.values()));

        assertEquals(1, service.estadisticasRecursos(lunes, lunes).get("Sala"));
        assertEquals(Map.of(lunes.toString(), 1), service.estadisticasActividades(lunes, lunes));
        assertTrue(service.estadisticasRecursos(lunes.plusDays(20), lunes.plusDays(25)).isEmpty());
    }

    @Test
    void rechazaPeriodosInvertidosYDevuelveVacioSinReservas() {
        LocalDate hoy = LocalDate.now();
        assertCodigo("VALIDATION", () -> service.estadisticasRecursos(hoy, hoy.minusDays(1)));
        assertCodigo("VALIDATION", () -> service.estadisticasActividades(null, hoy));
        assertTrue(service.estadisticasActividades(hoy, hoy.plusWeeks(4)).isEmpty());
        assertTrue(service.estadisticasRecursos(hoy, hoy.plusWeeks(4)).isEmpty());
    }


    @Test
    void calendarioMuestraActividadYFuncionarioPorHoraYRecurso() {
        Categoria sala = categoria("Sala", "R1", "R2");
        Recurso r1 = service.getRecursos().get(0);
        Recurso r2 = service.getRecursos().get(1);
        service.reservar(f1, "Reunión", manana, h(8), h(10), List.of(sala));          // R1
        Reserva cancelada = service.reservar(f1, "Cancelada", manana, h(8), h(9), List.of(sala)); // R2
        service.cancelarReserva(cancelada, f1);
        service.reservar(f1, "Otro día", pasado, h(8), h(10), List.of(sala));

        List<List<String>> matriz = service.calendarizarRecursos(manana, List.of(r1, r2),
                List.of(h(7), h(8), h(9), h(10)));
        assertEquals(List.of(
                List.of("", ""),
                List.of("Reunión - Nombre 222", ""),
                List.of("Reunión - Nombre 222", ""),
                List.of("", "")), matriz, "la hora final no se incluye; lo cancelado no aparece");
        assertEquals(List.of(), service.calendarizarRecursos(manana, List.of(r1), List.of()));
    }


    @Test
    void ochoClientesPidenElMismoRecursoYSoloUnoLoLogra() throws Exception {
        Categoria sala = categoria("Sala", "REC001");
        List<String> resultados = Collections.synchronizedList(new ArrayList<>());
        ejecutarEnParalelo(8, () -> resultados.add(intentarReservar(sala, h(8), h(10))));
        assertEquals(1, resultados.stream().filter("OK"::equals).count(), resultados.toString());
        assertEquals(7, resultados.stream().filter("CONFLICT"::equals).count(), resultados.toString());
        assertEquals(1, contar("reserva"));
        assertEquals(1, contar("reserva_recurso"));
    }

    @Test
    void seisClientesPidenUnaSalaConTresRecursosYSoloTresLaObtienen() throws Exception {
        Categoria sala = categoria("Sala", "R1", "R2", "R3");
        List<String> resultados = Collections.synchronizedList(new ArrayList<>());
        ejecutarEnParalelo(6, () -> resultados.add(intentarReservar(sala, h(8), h(10))));
        assertEquals(3, resultados.stream().filter("OK"::equals).count(), resultados.toString());
        assertEquals(3, resultados.stream().filter("CONFLICT"::equals).count(), resultados.toString());
        List<Reserva> guardadas = service.getReservas();
        assertEquals(List.of("RES-000001", "RES-000002", "RES-000003"), ids(guardadas));
        Set<String> recursosUsados = guardadas.stream().flatMap(r -> r.getRecursos().stream())
                .map(Recurso::getId).collect(Collectors.toSet());
        assertEquals(Set.of("R1", "R2", "R3"), recursosUsados, "cada reserva obtuvo un recurso distinto");
    }

    @Test
    void clientesQueReservanRecursosDistintosElMismoDiaNoSeBloqueanNiFallan() throws Exception {
        List<Categoria> categorias = new ArrayList<>();
        for (int i = 1; i <= 8; i++) categorias.add(categoria("Cat" + i, "REC-" + i));
        List<String> resultados = Collections.synchronizedList(new ArrayList<>());
        AtomicIndice indice = new AtomicIndice();
        ejecutarEnParalelo(8, () -> {
            Categoria propia = categorias.get(indice.siguiente());
            for (int hora = 8; hora < 11; hora++) resultados.add(intentarReservar(propia, h(hora), h(hora + 1)));
        });
        assertEquals(24, resultados.stream().filter("OK"::equals).count(), resultados.toString());
        List<String> esperados = new ArrayList<>();
        for (int n = 1; n <= 24; n++) esperados.add(String.format("RES-%06d", n));
        assertEquals(esperados, ids(service.getReservas()));
    }

    private String intentarReservar(Categoria categoria, LocalTime inicio, LocalTime fin) {
        try {
            service.reservar(f1, "Concurrente", manana, inicio, fin, List.of(categoria));
            return "OK";
        } catch (ServiceException e) {
            return e.getCodigo();
        }
    }

    private static final class AtomicIndice {
        private int valor = 0;

        synchronized int siguiente() {
            return valor++;
        }
    }

    private static void ejecutarEnParalelo(int hilos, Runnable tarea) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(hilos);
        CountDownLatch salida = new CountDownLatch(1);
        try {
            List<Future<Object>> futuros = new ArrayList<>();
            for (int i = 0; i < hilos; i++) {
                Callable<Object> trabajo = () -> {
                    salida.await();
                    tarea.run();
                    return null;
                };
                futuros.add(pool.submit(trabajo));
            }
            salida.countDown();
            for (Future<Object> futuro : futuros) futuro.get(120, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
    }
}