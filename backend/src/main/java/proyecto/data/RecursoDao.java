
package proyecto.data;

import proyecto.logic.Categoria;
import proyecto.logic.Recurso;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;


public final class RecursoDao {
    private static final String SELECT = "SELECT r.id, r.descripcion, c.id AS categoria_id, "
            + "c.descripcion AS categoria_descripcion FROM recurso r JOIN categoria c ON c.id = r.categoria_id";

    private final Connection connection;

    public RecursoDao(Connection connection) {
        this.connection = connection;
    }

    public Optional<Recurso> buscar(String id) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(SELECT + " WHERE r.id = ?")) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapear(rs)) : Optional.empty();
            }
        }
    }

    public List<Recurso> listar() throws SQLException {
        List<Recurso> lista = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(SELECT + " ORDER BY r.id");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) lista.add(mapear(rs));
        }
        return lista;
    }

    public List<Recurso> listarPorCategoria(String categoriaId) throws SQLException {
        List<Recurso> lista = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(SELECT + " WHERE r.categoria_id = ? ORDER BY r.id")) {
            ps.setString(1, categoriaId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) lista.add(mapear(rs));
            }
        }
        return lista;
    }


    public void insertar(String id, String categoriaId, String descripcion) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO recurso (id, categoria_id, descripcion) VALUES (?, ?, ?)")) {
            ps.setString(1, id);
            ps.setString(2, categoriaId);
            ps.setString(3, descripcion);
            ps.executeUpdate();
        }
    }


    public int actualizar(String id, String categoriaId, String descripcion) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "UPDATE recurso SET categoria_id = ?, descripcion = ? WHERE id = ?")) {
            ps.setString(1, categoriaId);
            ps.setString(2, descripcion);
            ps.setString(3, id);
            return ps.executeUpdate();
        }
    }


    public int borrar(String id) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("DELETE FROM recurso WHERE id = ?")) {
            ps.setString(1, id);
            return ps.executeUpdate();
        }
    }

    public boolean enUso(String id) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT 1 FROM reserva_recurso WHERE recurso_id = ? LIMIT 1")) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private static Recurso mapear(ResultSet rs) throws SQLException {
        Categoria categoria = new Categoria(rs.getString("categoria_id"), rs.getString("categoria_descripcion"));
        return new Recurso(rs.getString("id"), categoria, rs.getString("descripcion"));
    }
}