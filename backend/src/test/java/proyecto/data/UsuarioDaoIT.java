package proyecto.data;

import org.junit.jupiter.api.Test;
import proyecto.logic.Funcionario;
import proyecto.logic.Rol;
import proyecto.logic.Usuario;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UsuarioDaoIT extends BaseMySql {
    @Test
    void administradorSeGuardaYSeEncuentraSinFilaDeFuncionario() throws Exception {
        db.transaction(c -> {
            new UsuarioDao(c).insertar("admin1", "hash-a", Rol.ADMINISTRADOR);
            return null;
        });
        UsuarioDao.Credencial credencial = db.read(c -> new UsuarioDao(c).buscarCredencial("admin1")).orElseThrow();
        Usuario usuario = credencial.usuario();
        assertEquals("admin1", usuario.getId());
        assertEquals(Rol.ADMINISTRADOR, usuario.getRol());
        assertFalse(usuario instanceof Funcionario);
        assertNull(usuario.getClave(), "el hash no debe viajar dentro de la entidad");
        assertEquals("hash-a", credencial.hash());
    }

    @Test
    void funcionarioSeDevuelveComoFuncionarioConSusDatos() throws Exception {
        db.transaction(c -> {
            crearFuncionario(c, "f1");
            return null;
        });
        Usuario usuario = db.read(c -> new UsuarioDao(c).buscarCredencial("f1")).orElseThrow().usuario();
        Funcionario funcionario = assertInstanceOf(Funcionario.class, usuario);
        assertEquals("Nombre f1", funcionario.getNombre());
        assertEquals("8888-0000", funcionario.getTelefono());
        assertEquals(Rol.FUNCIONARIO, funcionario.getRol());
        assertNull(funcionario.getClave());
    }

    @Test
    void usuarioInexistenteDaVacio() throws Exception {
        assertTrue(db.read(c -> new UsuarioDao(c).buscarCredencial("nadie")).isEmpty());
        assertFalse(comprobar(c -> new UsuarioDao(c).existe("nadie")));
    }

    @Test
    void idRepetidoFallaConErrorDeClaveDuplicada() throws Exception {
        db.transaction(c -> {
            new UsuarioDao(c).insertar("u1", "h", Rol.ADMINISTRADOR);
            return null;
        });
        SQLException error = assertThrows(SQLException.class, () -> db.transaction(c -> {
            new UsuarioDao(c).insertar("u1", "otro", Rol.FUNCIONARIO);
            return null;
        }));
        assertEquals(1062, error.getErrorCode());
    }

    @Test
    void losIdsDistinguenMayusculasDeMinusculas() throws Exception {
        db.transaction(c -> {
            new UsuarioDao(c).insertar("Ana", "h1", Rol.ADMINISTRADOR);
            new UsuarioDao(c).insertar("ana", "h2", Rol.ADMINISTRADOR);
            return null;
        });
        assertTrue(comprobar(c -> new UsuarioDao(c).existe("Ana")));
        assertTrue(db.read(c -> new UsuarioDao(c).buscarCredencial("ANA")).isEmpty());
    }

    @Test
    void actualizarClaveCambiaElHashGuardado() throws Exception {
        db.transaction(c -> {
            new UsuarioDao(c).insertar("u1", "viejo", Rol.ADMINISTRADOR);
            return null;
        });
        int filas = db.transaction(c -> {
            UsuarioDao dao = new UsuarioDao(c);
            assertNotNull(dao.buscarCredencialParaActualizar("u1").orElseThrow());
            return dao.actualizarClave("u1", "nuevo");
        });
        assertEquals(1, filas);
        assertEquals("nuevo", db.read(c -> new UsuarioDao(c).buscarCredencial("u1")).orElseThrow().hash());
        assertEquals(0, (int) db.transaction(c -> new UsuarioDao(c).actualizarClave("nadie", "x")));
    }

    @Test
    void noSePuedeBorrarUnUsuarioQueTodaviaEsFuncionario() throws Exception {
        db.transaction(c -> {
            crearFuncionario(c, "f1");
            new UsuarioDao(c).insertar("a1", "h", Rol.ADMINISTRADOR);
            return null;
        });
        SQLException error = assertThrows(SQLException.class,
                () -> db.transaction(c -> new UsuarioDao(c).borrar("f1")));
        assertEquals(1451, error.getErrorCode());
        assertEquals(1, (int) db.transaction(c -> new UsuarioDao(c).borrar("a1")));
    }
}