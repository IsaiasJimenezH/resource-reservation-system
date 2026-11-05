package proyecto.data;

import proyecto.logic.Funcionario;
import proyecto.logic.Rol;
import proyecto.logic.Usuario;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;


public final class UsuarioDao {

    public record Credencial(Usuario usuario, String hash) { }

    private final Connection connection;

    public UsuarioDao(Connection connection) {
        this.connection = connection;
    }


    public Optional<Credencial> buscarCredencial(String id) throws SQLException {
        return buscarCredencial(id, false);
    }


    public Optional<Credencial> buscarCredencialParaActualizar(String id) throws SQLException {
        return buscarCredencial(id, true);
    }

    private Optional<Credencial> buscarCredencial(String id, boolean bloquear) throws SQLException {
        String sql = "SELECT u.id, u.clave, u.rol, f.nombre, f.telefono FROM usuario u "
                + "LEFT JOIN funcionario f ON f.id = u.id WHERE u.id = ?" + (bloquear ? " FOR UPDATE" : "");
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return Optional.empty();
                Rol rol = Rol.valueOf(rs.getString("rol"));
                Usuario usuario;
                if (rol == Rol.FUNCIONARIO && rs.getString("nombre") != null) {
                    Funcionario f = new Funcionario();
                    f.setId(rs.getString("id"));
                    f.setNombre(rs.getString("nombre"));
                    f.setTelefono(rs.getString("telefono"));
                    usuario = f;
                } else {
                    usuario = new Usuario(rs.getString("id"), null, rol);
                }
                return Optional.of(new Credencial(usuario, rs.getString("clave")));
            }
        }
    }

    public boolean existe(String id) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("SELECT 1 FROM usuario WHERE id = ?")) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }


    public void insertar(String id, String hash, Rol rol) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO usuario (id, clave, rol) VALUES (?, ?, ?)")) {
            ps.setString(1, id);
            ps.setString(2, hash);
            ps.setString(3, rol.name());
            ps.executeUpdate();
        }
    }


    public void guardarAdministrador(String id, String hash) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO usuario (id, clave, rol) VALUES (?, ?, 'ADMINISTRADOR') "
                        + "ON DUPLICATE KEY UPDATE clave = VALUES(clave), rol = 'ADMINISTRADOR'")) {
            ps.setString(1, id);
            ps.setString(2, hash);
            ps.executeUpdate();
        }
    }


    public int actualizarClave(String id, String hash) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("UPDATE usuario SET clave = ? WHERE id = ?")) {
            ps.setString(1, hash);
            ps.setString(2, id);
            return ps.executeUpdate();
        }
    }


    public int borrar(String id) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("DELETE FROM usuario WHERE id = ?")) {
            ps.setString(1, id);
            return ps.executeUpdate();
        }
    }
}
