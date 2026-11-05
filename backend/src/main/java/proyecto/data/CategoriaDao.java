package proyecto.data;

import proyecto.logic.Categoria;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;


public final class CategoriaDao {
    private final Connection connection;

    public CategoriaDao(Connection connection) {
        this.connection = connection;
    }

    public Optional<Categoria> buscar(String id) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT id, descripcion FROM categoria WHERE id = ?")) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapear(rs)) : Optional.empty();
            }
        }
    }

    public List<Categoria> listar() throws SQLException {
        List<Categoria> lista = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement("SELECT id, descripcion FROM categoria ORDER BY id");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) lista.add(mapear(rs));
        }
        return lista;
    }

    public void insertar(String id, String descripcion) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO categoria (id, descripcion) VALUES (?, ?)")) {
            ps.setString(1, id);
            ps.setString(2, descripcion);
            ps.executeUpdate();
        }
    }


    public int actualizar(String id, String descripcion) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "UPDATE categoria SET descripcion = ? WHERE id = ?")) {
            ps.setString(1, descripcion);
            ps.setString(2, id);
            return ps.executeUpdate();
        }
    }


    public int borrar(String id) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("DELETE FROM categoria WHERE id = ?")) {
            ps.setString(1, id);
            return ps.executeUpdate();
        }
    }

    public boolean enUso(String id) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT 1 FROM recurso WHERE categoria_id = ? LIMIT 1")) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private static Categoria mapear(ResultSet rs) throws SQLException {
        return new Categoria(rs.getString("id"), rs.getString("descripcion"));
    }
}
