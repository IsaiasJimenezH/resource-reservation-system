package proyecto.data;

import org.junit.jupiter.api.Test;
import proyecto.logic.Funcionario;
import proyecto.logic.Rol;

import java.sql.SQLException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FuncionarioDaoIT extends BaseMySql {
    @Test
    void seGuardaYSeBuscaPorId() throws Exception {
        db.transaction(c -> {
            crearFuncionario(c, "f1");
            return null;
        });
        Funcionario f = db.read(c -> new FuncionarioDao(c).buscar("f1")).orElseThrow();
        assertEquals("Nombre f1", f.getNombre());
        assertEquals("8888-0000", f.getTelefono());
        assertEquals(Rol.FUNCIONARIO, f.getRol());
        assertNull(f.getClave(), "la clave nunca se carga en la entidad");
        assertTrue(db.read(c -> new FuncionarioDao(c).buscar("otro")).isEmpty());
    }

    @Test
    void listarDevuelveTodosOrdenadosPorId() throws Exception {
        db.transaction(c -> {
            crearFuncionario(c, "f3");
            crearFuncionario(c, "f1");
            crearFuncionario(c, "f2");
            return null;
        });
        List<String> ids = db.read(c -> new FuncionarioDao(c).listar()).stream().map(Funcionario::getId).toList();
        assertEquals(List.of("f1", "f2", "f3"), ids);
    }

    @Test
    void actualizarCambiaNombreYTelefono() throws Exception {
        db.transaction(c -> {
            crearFuncionario(c, "f1");
            return null;
        });
        assertEquals(1, (int) db.transaction(c -> new FuncionarioDao(c).actualizar("f1", "Ana Mora", "2222-3333")));
        Funcionario f = db.read(c -> new FuncionarioDao(c).buscar("f1")).orElseThrow();
        assertEquals("Ana Mora", f.getNombre());
        assertEquals("2222-3333", f.getTelefono());
        assertEquals(0, (int) db.transaction(c -> new FuncionarioDao(c).actualizar("nadie", "x", "1")));
    }

    @Test
    void unFuncionarioSinUsuarioFallaPorClaveForanea() {
        SQLException error = assertThrows(SQLException.class, () -> db.transaction(c -> {
            new FuncionarioDao(c).insertar("huerfano", "Sin usuario", "1111");
            return null;
        }));
        assertEquals(1452, error.getErrorCode());
    }

    @Test
    void textoMasLargoQueLaColumnaSeRechazaSinGuardarNada() throws Exception {
        assertThrows(SQLException.class, () -> db.transaction(c -> {
            new UsuarioDao(c).insertar("f1", "h", Rol.FUNCIONARIO);
            new FuncionarioDao(c).insertar("f1", "x".repeat(256), "8888-0000");
            return null;
        }));
        assertFalse(comprobar(c -> new UsuarioDao(c).existe("f1")), "el rollback debe deshacer también el usuario");
    }

    @Test
    void conReservasNoSePuedeBorrar() throws Exception {
        db.transaction(c -> {
            crearFuncionario(c, "f1");
            crearReserva(c, "RES-000001", "f1");
            return null;
        });
        assertTrue(comprobar(c -> new FuncionarioDao(c).tieneReservas("f1")));
        SQLException error = assertThrows(SQLException.class,
                () -> db.transaction(c -> new FuncionarioDao(c).borrar("f1")));
        assertEquals(1451, error.getErrorCode());
    }

    @Test
    void sinReservasSePuedeBorrar() throws Exception {
        db.transaction(c -> {
            crearFuncionario(c, "f1");
            return null;
        });
        assertFalse(comprobar(c -> new FuncionarioDao(c).tieneReservas("f1")));
        assertEquals(1, (int) db.transaction(c -> new FuncionarioDao(c).borrar("f1")));
        assertTrue(db.read(c -> new FuncionarioDao(c).buscar("f1")).isEmpty());
    }
}