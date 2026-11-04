package proyecto.data;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import proyecto.logic.Rol;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;


public abstract class BaseMySql {
    private TestDatabase prueba;
    protected Database db;

    @BeforeEach
    protected void crearEsquema() throws Exception {
        prueba = TestDatabase.crear();
        db = prueba.database();
    }

    @AfterEach
    protected void eliminarEsquema() throws Exception {
        if (prueba != null) prueba.close();
    }


    protected boolean comprobar(Database.Work<Boolean> consulta) throws SQLException {
        return db.read(consulta);
    }


    protected static void ejecutar(Connection c, String sql, Object... parametros) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < parametros.length; i++) ps.setObject(i + 1, parametros[i]);
            ps.executeUpdate();
        }
    }


    protected static void crearFuncionario(Connection c, String id) throws SQLException {
        new UsuarioDao(c).insertar(id, "hash-" + id, Rol.FUNCIONARIO);
        new FuncionarioDao(c).insertar(id, "Nombre " + id, "8888-0000");
    }

    protected static void crearReserva(Connection c, String reservaId, String funcionarioId) throws SQLException {
        ejecutar(c, "INSERT INTO reserva (id, funcionario_id, actividad, fecha, hora_inicio, hora_fin) "
                + "VALUES (?, ?, 'Reunión', '2030-01-15', '08:00:00', '10:00:00')", reservaId, funcionarioId);
    }
}