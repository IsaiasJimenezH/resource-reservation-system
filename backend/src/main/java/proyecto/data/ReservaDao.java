package proyecto.data;

import proyecto.logic.Categoria;
import proyecto.logic.EstadoReserva;
import proyecto.logic.Funcionario;
import proyecto.logic.Recurso;
import proyecto.logic.Reserva;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;


public final class ReservaDao {
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm:ss");

    private static final String SELECT_RESERVAS = """
            SELECT r.id, r.actividad, r.fecha, r.hora_inicio, r.hora_fin, r.estado,
                   f.id AS funcionario_id, f.nombre AS funcionario_nombre, f.telefono AS funcionario_telefono,
                   rc.id AS recurso_id, rc.descripcion AS recurso_descripcion,
                   c.id AS categoria_id, c.descripcion AS categoria_descripcion
            FROM reserva r
            JOIN funcionario f ON f.id = r.funcionario_id
            LEFT JOIN reserva_recurso rr ON rr.reserva_id = r.id
            LEFT JOIN recurso rc ON rc.id = rr.recurso_id
            LEFT JOIN categoria c ON c.id = rc.categoria_id
            """;
    private static final String ORDEN_CRONOLOGICO = "r.fecha, r.hora_inicio, r.id, rc.id";

    public record Ocupacion(String recursoId, LocalTime inicio, LocalTime fin, String actividad, String funcionario) { }

    @FunctionalInterface
    private interface Parametros {
        void asignar(PreparedStatement ps) throws SQLException;
    }

    private final Connection connection;

    public ReservaDao(Connection connection) {
        this.connection = connection;
    }


    public Optional<Reserva> buscar(String id) throws SQLException {
        return consultar(" WHERE r.id = ?", "rc.id", "", ps -> ps.setString(1, id)).stream().findFirst();
    }

    public Optional<Reserva> buscarParaActualizar(String id) throws SQLException {
        return consultar(" WHERE r.id = ?", "rc.id", " FOR UPDATE OF r", ps -> ps.setString(1, id)).stream().findFirst();
    }

    public List<Reserva> listar() throws SQLException {
        return consultar("", "r.id, rc.id", "", ps -> { });
    }

    public List<Reserva> listarDe(String funcionarioId) throws SQLException {
        return consultar(" WHERE r.funcionario_id = ?", ORDEN_CRONOLOGICO, "", ps -> ps.setString(1, funcionarioId));
    }

    public List<Reserva> listarActivasEntre(LocalDate desde, LocalDate hasta) throws SQLException {
        return consultar(" WHERE r.estado = 'ACTIVA' AND r.fecha BETWEEN ? AND ?", ORDEN_CRONOLOGICO, "", ps -> {
            ps.setString(1, desde.toString());
            ps.setString(2, hasta.toString());
        });
    }

    private List<Reserva> consultar(String where, String orden, String bloqueo, Parametros parametros)
            throws SQLException {
        Map<String, Reserva> porId = new LinkedHashMap<>();
        try (PreparedStatement ps = connection.prepareStatement(
                SELECT_RESERVAS + where + " ORDER BY " + orden + bloqueo)) {
            parametros.asignar(ps);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Reserva reserva = porId.get(rs.getString("id"));
                    if (reserva == null) {
                        reserva = mapearReserva(rs);
                        porId.put(reserva.getId(), reserva);
                    }
                    String recursoId = rs.getString("recurso_id");
                    if (recursoId != null) {
                        Categoria categoria = new Categoria(rs.getString("categoria_id"),
                                rs.getString("categoria_descripcion"));
                        reserva.getRecursos().add(new Recurso(recursoId, categoria, rs.getString("recurso_descripcion")));
                    }
                }
            }
        }
        return new ArrayList<>(porId.values());
    }

    private static Reserva mapearReserva(ResultSet rs) throws SQLException {
        Funcionario funcionario = new Funcionario(); // la clave NUNCA se carga
        funcionario.setId(rs.getString("funcionario_id"));
        funcionario.setNombre(rs.getString("funcionario_nombre"));
        funcionario.setTelefono(rs.getString("funcionario_telefono"));
        return new Reserva(rs.getString("id"), funcionario, rs.getString("actividad"),
                LocalDate.parse(rs.getString("fecha")),
                LocalTime.parse(rs.getString("hora_inicio")),
                LocalTime.parse(rs.getString("hora_fin")),
                new ArrayList<>(), EstadoReserva.valueOf(rs.getString("estado")));
    }


    public List<Recurso> bloquearRecursosDeCategorias(Collection<String> categoriaIds) throws SQLException {
        List<Recurso> recursos = new ArrayList<>();
        if (categoriaIds.isEmpty()) return recursos;
        String sql = "SELECT rc.id, rc.descripcion, c.id AS categoria_id, c.descripcion AS categoria_descripcion "
                + "FROM recurso rc JOIN categoria c ON c.id = rc.categoria_id "
                + "WHERE rc.categoria_id IN (" + marcas(categoriaIds.size()) + ") ORDER BY rc.id FOR UPDATE OF rc";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            int i = 1;
            for (String id : categoriaIds) ps.setString(i++, id);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Categoria categoria = new Categoria(rs.getString("categoria_id"), rs.getString("categoria_descripcion"));
                    recursos.add(new Recurso(rs.getString("id"), categoria, rs.getString("descripcion")));
                }
            }
        }
        return recursos;
    }


    public Set<String> recursosOcupados(LocalDate fecha, LocalTime inicio, LocalTime fin,
                                        Collection<String> recursoIds) throws SQLException {
        Set<String> ocupados = new HashSet<>();
        if (recursoIds.isEmpty()) return ocupados;
        String sql = "SELECT rr.recurso_id FROM reserva_recurso rr JOIN reserva r ON r.id = rr.reserva_id "
                + "WHERE r.fecha = ? AND r.estado = 'ACTIVA' AND r.hora_inicio < ? AND r.hora_fin > ? "
                + "AND rr.recurso_id IN (" + marcas(recursoIds.size()) + ")";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, fecha.toString());
            ps.setString(2, hora(fin));
            ps.setString(3, hora(inicio));
            int i = 4;
            for (String id : recursoIds) ps.setString(i++, id);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) ocupados.add(rs.getString(1));
            }
        }
        return ocupados;
    }

    public void insertar(String id, String funcionarioId, String actividad, LocalDate fecha,
                         LocalTime inicio, LocalTime fin) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO reserva (id, funcionario_id, actividad, fecha, hora_inicio, hora_fin, estado) "
                        + "VALUES (?, ?, ?, ?, ?, ?, 'ACTIVA')")) {
            ps.setString(1, id);
            ps.setString(2, funcionarioId);
            ps.setString(3, actividad);
            ps.setString(4, fecha.toString());
            ps.setString(5, hora(inicio));
            ps.setString(6, hora(fin));
            ps.executeUpdate();
        }
    }

    public void asignarRecurso(String reservaId, String recursoId) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO reserva_recurso (reserva_id, recurso_id) VALUES (?, ?)")) {
            ps.setString(1, reservaId);
            ps.setString(2, recursoId);
            ps.executeUpdate();
        }
    }

    public void cancelar(String id) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("UPDATE reserva SET estado = 'CANCELADA' WHERE id = ?")) {
            ps.setString(1, id);
            ps.executeUpdate();
        }
    }


    public List<Ocupacion> ocupaciones(LocalDate fecha, Collection<String> recursoIds) throws SQLException {
        List<Ocupacion> lista = new ArrayList<>();
        if (recursoIds.isEmpty()) return lista;
        String sql = "SELECT rr.recurso_id, r.hora_inicio, r.hora_fin, r.actividad, f.nombre "
                + "FROM reserva r JOIN reserva_recurso rr ON rr.reserva_id = r.id "
                + "JOIN funcionario f ON f.id = r.funcionario_id "
                + "WHERE r.fecha = ? AND r.estado = 'ACTIVA' AND rr.recurso_id IN (" + marcas(recursoIds.size()) + ") "
                + "ORDER BY r.id";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, fecha.toString());
            int i = 2;
            for (String id : recursoIds) ps.setString(i++, id);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    lista.add(new Ocupacion(rs.getString(1), LocalTime.parse(rs.getString(2)),
                            LocalTime.parse(rs.getString(3)), rs.getString(4), rs.getString(5)));
                }
            }
        }
        return lista;
    }

    public Map<String, Integer> contarRecursosPorCategoria(LocalDate desde, LocalDate hasta) throws SQLException {
        Map<String, Integer> resultado = new LinkedHashMap<>();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT c.descripcion, COUNT(*) FROM reserva r "
                        + "JOIN reserva_recurso rr ON rr.reserva_id = r.id "
                        + "JOIN recurso rc ON rc.id = rr.recurso_id "
                        + "JOIN categoria c ON c.id = rc.categoria_id "
                        + "WHERE r.estado = 'ACTIVA' AND r.fecha BETWEEN ? AND ? GROUP BY c.descripcion")) {
            ps.setString(1, desde.toString());
            ps.setString(2, hasta.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) resultado.put(rs.getString(1), rs.getInt(2));
            }
        }
        return resultado;
    }

    public Map<String, Integer> contarReservasPorSemana(LocalDate desde, LocalDate hasta) throws SQLException {
        Map<String, Integer> resultado = new LinkedHashMap<>();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT DATE_SUB(r.fecha, INTERVAL WEEKDAY(r.fecha) DAY) AS lunes, COUNT(*) FROM reserva r "
                        + "WHERE r.estado = 'ACTIVA' AND r.fecha BETWEEN ? AND ? GROUP BY lunes ORDER BY lunes")) {
            ps.setString(1, desde.toString());
            ps.setString(2, hasta.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) resultado.put(rs.getString(1), rs.getInt(2));
            }
        }
        return resultado;
    }


    private static String hora(LocalTime hora) {
        return hora.format(HORA);
    }

    private static String marcas(int cantidad) {
        return String.join(",", java.util.Collections.nCopies(cantidad, "?"));
    }
}