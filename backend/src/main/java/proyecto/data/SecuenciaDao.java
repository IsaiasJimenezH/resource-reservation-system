package proyecto.data;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;


public final class SecuenciaDao {
    private final Connection connection;

    public SecuenciaDao(Connection connection) {
        this.connection = connection;
    }

    public long siguiente(String nombre) throws SQLException {
        if (connection.getAutoCommit())
            throw new IllegalStateException("SecuenciaDao.siguiente() debe ejecutarse dentro de una transacción");
        long actual;
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT siguiente FROM secuencia WHERE nombre = ? FOR UPDATE")) {
            ps.setString(1, nombre);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new IllegalStateException("No existe la secuencia '" + nombre + "'");
                actual = rs.getLong(1);
            }
        }
        try (PreparedStatement ps = connection.prepareStatement(
                "UPDATE secuencia SET siguiente = siguiente + 1 WHERE nombre = ?")) {
            ps.setString(1, nombre);
            ps.executeUpdate();
        }
        return actual;
    }
}