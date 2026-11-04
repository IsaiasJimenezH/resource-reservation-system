package proyecto.data;

import org.junit.jupiter.api.Test;

import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;


class DatabaseTest {
    private Properties valida() {
        Properties p = new Properties();
        p.setProperty("database_server", "localhost");
        p.setProperty("database_port", "3306");
        p.setProperty("database_user", "reservas_app");
        p.setProperty("database_password", "x");
        p.setProperty("database_name", "SistemaReservas");
        return p;
    }

    @Test
    void aceptaUnaConfiguracionCompleta() {
        assertDoesNotThrow(() -> Database.fromProperties(valida()));
    }

    @Test
    void indicaQueClaveFalta() {
        Properties p = valida();
        p.remove("database_user");
        IllegalStateException error = assertThrows(IllegalStateException.class, () -> Database.fromProperties(p));
        assertTrue(error.getMessage().contains("database_user"));
    }

    @Test
    void rechazaUnPuertoQueNoEsNumero() {
        Properties p = valida();
        p.setProperty("database_port", "abc");
        assertThrows(IllegalStateException.class, () -> Database.fromProperties(p));
    }

    @Test
    void rechazaUnDriverInexistente() {
        Properties p = valida();
        p.setProperty("database_driver", "no.existe.Driver");
        assertThrows(IllegalStateException.class, () -> Database.fromProperties(p));
    }
}