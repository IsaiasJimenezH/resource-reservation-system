package proyecto.data;

import org.junit.jupiter.api.Test;
import proyecto.logic.Categoria;
import proyecto.logic.Recurso;

import java.sql.SQLException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CategoriaRecursoDaoIT extends BaseMySql {
    private void categoria(String id, String descripcion) throws SQLException {
        db.transaction(c -> {
            new CategoriaDao(c).insertar(id, descripcion);
            return null;
        });
    }

    private void recurso(String id, String categoriaId, String descripcion) throws SQLException {
        db.transaction(c -> {
            new RecursoDao(c).insertar(id, categoriaId, descripcion);
            return null;
        });
    }

    @Test
    void categoriaSeGuardaListaBuscaYActualiza() throws Exception {
        categoria("CAT-000002", "Laptop");
        categoria("CAT-000001", "Sala");
        List<String> ids = db.read(c -> new CategoriaDao(c).listar()).stream().map(Categoria::getId).toList();
        assertEquals(List.of("CAT-000001", "CAT-000002"), ids);
        assertEquals("Sala", db.read(c -> new CategoriaDao(c).buscar("CAT-000001")).orElseThrow().getDescripcion());
        assertEquals(1, (int) db.transaction(c -> new CategoriaDao(c).actualizar("CAT-000001", "Sala grande")));
        assertEquals("Sala grande", db.read(c -> new CategoriaDao(c).buscar("CAT-000001")).orElseThrow().getDescripcion());
        assertTrue(db.read(c -> new CategoriaDao(c).buscar("CAT-999999")).isEmpty());
        assertEquals(0, (int) db.transaction(c -> new CategoriaDao(c).actualizar("CAT-999999", "x")));
    }

    @Test
    void categoriaUsadaPorUnRecursoNoSePuedeBorrar() throws Exception {
        categoria("CAT-000001", "Sala");
        recurso("R1", "CAT-000001", "Sala 1");
        assertTrue(comprobar(c -> new CategoriaDao(c).enUso("CAT-000001")));
        SQLException error = assertThrows(SQLException.class,
                () -> db.transaction(c -> new CategoriaDao(c).borrar("CAT-000001")));
        assertEquals(1451, error.getErrorCode());
        db.transaction(c -> new RecursoDao(c).borrar("R1"));
        assertFalse(comprobar(c -> new CategoriaDao(c).enUso("CAT-000001")));
        assertEquals(1, (int) db.transaction(c -> new CategoriaDao(c).borrar("CAT-000001")));
    }

    @Test
    void recursoSeDevuelveConSuCategoriaCompleta() throws Exception {
        categoria("CAT-000001", "Sala");
        recurso("R1", "CAT-000001", "Sala 1 primer piso");
        Recurso r = db.read(c -> new RecursoDao(c).buscar("R1")).orElseThrow();
        assertEquals("Sala 1 primer piso", r.getDescripcion());
        assertEquals("CAT-000001", r.getCategoria().getId());
        assertEquals("Sala", r.getCategoria().getDescripcion());
        assertTrue(db.read(c -> new RecursoDao(c).buscar("nadie")).isEmpty());
    }

    @Test
    void listarPorCategoriaSoloTraeLosDeEsaCategoria() throws Exception {
        categoria("CAT-000001", "Sala");
        categoria("CAT-000002", "Laptop");
        recurso("R2", "CAT-000001", "Sala 2");
        recurso("R1", "CAT-000001", "Sala 1");
        recurso("L1", "CAT-000002", "Laptop 1");
        assertEquals(List.of("R1", "R2"),
                db.read(c -> new RecursoDao(c).listarPorCategoria("CAT-000001")).stream().map(Recurso::getId).toList());
        assertEquals(List.of("L1", "R1", "R2"),
                db.read(c -> new RecursoDao(c).listar()).stream().map(Recurso::getId).toList());
    }

    @Test
    void recursoConCategoriaInexistenteFalla() {
        SQLException error = assertThrows(SQLException.class, () -> recurso("R1", "CAT-999999", "Sala"));
        assertEquals(1452, error.getErrorCode());
    }

    @Test
    void recursoConIdRepetidoFalla() throws Exception {
        categoria("CAT-000001", "Sala");
        recurso("R1", "CAT-000001", "Sala 1");
        SQLException error = assertThrows(SQLException.class, () -> recurso("R1", "CAT-000001", "Otra"));
        assertEquals(1062, error.getErrorCode());
    }

    @Test
    void actualizarRecursoPuedeCambiarDeCategoria() throws Exception {
        categoria("CAT-000001", "Sala");
        categoria("CAT-000002", "Laptop");
        recurso("R1", "CAT-000001", "Sala 1");
        assertEquals(1, (int) db.transaction(c -> new RecursoDao(c).actualizar("R1", "CAT-000002", "Laptop vieja")));
        Recurso r = db.read(c -> new RecursoDao(c).buscar("R1")).orElseThrow();
        assertEquals("CAT-000002", r.getCategoria().getId());
        assertEquals("Laptop vieja", r.getDescripcion());
    }

    @Test
    void recursoAsignadoAUnaReservaNoSePuedeBorrar() throws Exception {
        categoria("CAT-000001", "Sala");
        recurso("R1", "CAT-000001", "Sala 1");
        db.transaction(c -> {
            crearFuncionario(c, "f1");
            crearReserva(c, "RES-000001", "f1");
            ejecutar(c, "INSERT INTO reserva_recurso (reserva_id, recurso_id) VALUES (?, ?)", "RES-000001", "R1");
            return null;
        });
        assertTrue(comprobar(c -> new RecursoDao(c).enUso("R1")));
        SQLException error = assertThrows(SQLException.class,
                () -> db.transaction(c -> new RecursoDao(c).borrar("R1")));
        assertEquals(1451, error.getErrorCode());
    }
}