package proyecto.logic;

import org.junit.jupiter.api.Test;
import proyecto.data.Database;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;


class CrearAdministradorTest {
    private final Database sinBase = new Database(null, "localhost", 1, "inexistente", "u", "p");

    @Test
    void rechazaIdsInvalidos() {
        for (String id : new String[]{null, "", "   ", "con espacio", "x".repeat(65), "a/b"}) {
            assertThrows(IllegalArgumentException.class, () -> CrearAdministrador.crear(sinBase, id, "ClaveSegura1"), id);
        }
    }

    @Test
    void rechazaClavesDebiles() {
        assertThrows(IllegalArgumentException.class, () -> CrearAdministrador.crear(sinBase, "admin", null));
        assertThrows(IllegalArgumentException.class, () -> CrearAdministrador.crear(sinBase, "admin", "        "));
        assertThrows(IllegalArgumentException.class, () -> CrearAdministrador.crear(sinBase, "admin", "corta"));
        assertThrows(IllegalArgumentException.class, () -> CrearAdministrador.crear(sinBase, "admin", "x".repeat(129)));
        assertThrows(IllegalArgumentException.class, () -> CrearAdministrador.crear(sinBase, "administrador", "Administrador"),
                "la clave no puede ser igual al ID");
    }

    @Test
    void sinBaseDeDatosInformaQueMySqlNoRespondeSinMostrarLaClave() {
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> CrearAdministrador.crear(sinBase, "admin", "ClaveSegura1"));
        assertEquals(false, error.getMessage().contains("ClaveSegura1"));
    }
}