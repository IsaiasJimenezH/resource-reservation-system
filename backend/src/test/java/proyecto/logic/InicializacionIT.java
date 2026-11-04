package proyecto.logic;

import org.junit.jupiter.api.Test;
import proyecto.data.BaseMySql;

import java.sql.ResultSet;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;


class InicializacionIT extends BaseMySql {
    @Test
    void elAdministradorCreadoPuedeIniciarSesionYSuClaveQuedaConHash() throws Exception {
        CrearAdministrador.crear(db, "  admin  ", "ClaveSegura1");
        Usuario admin = new Service(db).login("admin", "ClaveSegura1");
        assertEquals(Rol.ADMINISTRADOR, admin.getRol());
        assertEquals("admin", admin.getId());
        String guardada = db.read(c -> {
            try (Statement st = c.createStatement();
                 ResultSet rs = st.executeQuery("SELECT clave FROM usuario WHERE id = 'admin'")) {
                rs.next();
                return rs.getString(1);
            }
        });
        assertNotEquals("ClaveSegura1", guardada);
        assertTrue(guardada.startsWith("pbkdf2_sha256$"));
        assertTrue(new Service(db).getFuncionarios().isEmpty(), "un administrador no es funcionario");
    }

    @Test
    void nuncaSobrescribeUnUsuarioExistente() throws Exception {
        CrearAdministrador.crear(db, "admin", "ClaveSegura1");
        IllegalStateException repetido = assertThrows(IllegalStateException.class,
                () -> CrearAdministrador.crear(db, "admin", "OtraClaveDistinta2"));
        assertTrue(repetido.getMessage().contains("Ya existe"));
        Service service = new Service(db);
        assertEquals("admin", service.login("admin", "ClaveSegura1").getId(), "la clave original no cambió");
        assertThrows(ServiceException.class, () -> service.login("admin", "OtraClaveDistinta2"));

        service.guardarFuncionario(null, "func1", "Ana Mora", "8888-0000");
        assertThrows(IllegalStateException.class, () -> CrearAdministrador.crear(db, "func1", "ClaveSegura1"),
                "tampoco debe convertir a un funcionario en administrador");
        assertEquals(Rol.FUNCIONARIO, service.login("func1", "func1").getRol());
    }

    @Test
    void sePuedenCrearVariosAdministradores() throws Exception {
        CrearAdministrador.crear(db, "admin1", "ClaveSegura1");
        CrearAdministrador.crear(db, "admin2", "ClaveSegura2");
        Service service = new Service(db);
        assertEquals(Rol.ADMINISTRADOR, service.login("admin1", "ClaveSegura1").getRol());
        assertEquals(Rol.ADMINISTRADOR, service.login("admin2", "ClaveSegura2").getRol());
    }

    @Test
    void losDatosDeDemostracionSeCarganUnaSolaVezYNoCreanUsuarios() throws Exception {
        Service service = new Service(db);
        assertTrue(CargarDatosDemo.cargar(service));
        assertEquals(3, service.getCategorias().size());
        assertEquals(6, service.getRecursos().size());
        assertTrue(service.getFuncionarios().isEmpty());
        int usuarios = db.read(c -> {
            try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM usuario")) {
                rs.next();
                return rs.getInt(1);
            }
        });
        assertEquals(0, usuarios, "los datos de demostración no incluyen cuentas ni claves");

        assertFalse(CargarDatosDemo.cargar(service), "la segunda ejecución no debe duplicar nada");
        assertEquals(3, service.getCategorias().size());
        assertEquals(6, service.getRecursos().size());
    }

    @Test
    void noCargaDatosDeDemostracionSiYaHayCategorias() throws Exception {
        Service service = new Service(db);
        service.guardarCategoria(null, "Mi categoría real");
        assertFalse(CargarDatosDemo.cargar(service));
        assertEquals(1, service.getCategorias().size());
        assertTrue(service.getRecursos().isEmpty());
    }
}