package proyecto.data;

import proyecto.logic.Funcionario;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;


public final class FuncionarioDao {
    private static final String SELECT = "SELECT id, nombre, telefono FROM funcionario";

    private final Connection connection;

    public FuncionarioDao(Connection connection) {
        this.connection = connection;
    }

    public Optional<Funcionario> buscar(String id) throws SQLException {
        return buscar(id, false);
    }


    public Optional<Funcionario> buscarParaActualizar(String id) throws SQLException {
        return buscar(id, true);
    }

    private Optional<Funcionario> buscar(String id, boolean bloquear) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                SELECT + " WHERE id = ?" + (bloquear ? " FOR UPDATE" : ""))) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapear(rs)) : Optional.empty();
            }
        }
    }


    public List<Funcionario> listar() throws SQLException {
        List<Funcionario> lista = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(SELECT + " ORDER BY id");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) lista.add(mapear(rs));
        }
        return lista;
    }

    public void insertar(String id, String nombre, String telefono) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO funcionario (id, nombre, telefono) VALUES (?, ?, ?)")) {
            ps.setString(1, id);
            ps.setString(2, nombre);
            ps.setString(3, telefono);
            ps.executeUpdate();
        }
    }


    public int actualizar(String id, String nombre, String telefono) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "UPDATE funcionario SET nombre = ?, telefono = ? WHERE id = ?")) {
            ps.setString(1, nombre);
            ps.setString(2, telefono);
            ps.setString(3, id);
            return ps.executeUpdate();
        }
    }


    public int borrar(String id) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("DELETE FROM funcionario WHERE id = ?")) {
            ps.setString(1, id);
            return ps.executeUpdate();
        }
    }

    public boolean tieneReservas(String id) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT 1 FROM reserva WHERE funcionario_id = ? LIMIT 1")) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private static Funcionario mapear(ResultSet rs) throws SQLException {
        Funcionario f = new Funcionario(); // rol FUNCIONARIO; la clave NUNCA se carga
        f.setId(rs.getString("id"));
        f.setNombre(rs.getString("nombre"));
        f.setTelefono(rs.getString("telefono"));
        return f;
    }
}