package proyecto.data;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;


class DatabaseIT {
    private TestDatabase prueba;
    private Database db;

    @BeforeEach
    void crearEsquema() throws Exception {
        prueba = TestDatabase.crear();
        db = prueba.database();
    }

    @AfterEach
    void eliminarEsquema() throws Exception {
        if (prueba != null) prueba.close();
    }

    @Test
    void esquemaTieneLasTablasYLasSecuenciasIniciales() throws Exception {
        int secuencias = db.read(c -> {
            try (Statement st = c.createStatement();
                 ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM secuencia WHERE siguiente = 1")) {
                rs.next();
                return rs.getInt(1);
            }
        });
        assertEquals(2, secuencias); // 'categoria' y 'reserva'
    }

    @Test
    void cadaLlamadaAbreUnaConexionDistinta() throws Exception {
        try (Connection a = db.getConnection(); Connection b = db.getConnection()) {
            assertNotSame(a, b);
        }
    }

    @Test
    void transactionHaceCommitSiTodoSaleBien() throws Exception {
        db.transaction(c -> {
            insertarCategoria(c, "CAT-000001", "Sala");
            insertarCategoria(c, "CAT-000002", "Laptop");
            return null;
        });
        assertEquals(2, contarCategorias());
    }

    @Test
    void transactionHaceRollbackCompletoSiFallaAlFinal() throws SQLException {
        assertThrows(SQLException.class, () -> db.transaction(c -> {
            insertarCategoria(c, "CAT-000001", "Sala");
            insertarCategoria(c, "CAT-000002", "Laptop");
            insertarCategoria(c, "CAT-000001", "Repetida"); // viola la clave primaria
            return null;
        }));
        assertEquals(0, contarCategorias(), "no debe quedar ningún registro parcial");
    }

    @Test
    void transactionHaceRollbackSiLaLogicaLanzaUnErrorDeNegocio() throws SQLException {
        assertThrows(IllegalStateException.class, () -> db.transaction(c -> {
            insertarCategoria(c, "CAT-000001", "Sala");
            throw new IllegalStateException("regla de negocio violada");
        }));
        assertEquals(0, contarCategorias());
    }

    private static void insertarCategoria(Connection c, String id, String descripcion) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO categoria (id, descripcion) VALUES (?, ?)")) {
            ps.setString(1, id);
            ps.setString(2, descripcion);
            ps.executeUpdate();
        }
    }

    private int contarCategorias() throws SQLException {
        return db.read(c -> {
            try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM categoria")) {
                rs.next();
                return rs.getInt(1);
            }
        });
    }
}