package proyecto.logic;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.time.*;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

/** Simula copias recibidas por sockets: no usar la identidad del objeto original. */
class DetachedEntitiesTest {
    @TempDir Path directory;
    private Service service() throws Exception { return new Service(directory.resolve("datos.xml")); }

    @Test void modificaYBorraFuncionarioPorId() throws Exception {
        Service s = service();
        s.guardarFuncionario(null, "333", "Ana", "88889999");
        Funcionario copy = new Funcionario("333", "Nombre viejo", "0000");
        s.guardarFuncionario(copy, "333", "Nombre nuevo", "22223333");
        assertEquals("Nombre nuevo", service().buscarFuncionarios("333", "").get(0).getNombre());
        s.borrarFuncionario(copy);
        assertTrue(service().buscarFuncionarios("333", "").isEmpty());
    }

    @Test void modificaYBorraCategoriaYRecursoPorId() throws Exception {
        Service s = service();
        Categoria original = s.guardarCategoria(null, "Sala");
        Categoria copy = new Categoria(original.getId(), "Descripción vieja");
        s.guardarCategoria(copy, "Sala nueva");
        s.guardarRecurso(null, "R1", copy, "Recurso");
        s.guardarRecurso(new Recurso("R1", copy, "Viejo"), "R1", copy, "Actualizado");
        assertEquals("Sala nueva", service().getRecursos().get(0).getCategoria().getDescripcion());
        assertEquals("Actualizado", service().getRecursos().get(0).getDescripcion());
        s.borrarRecurso(new Recurso("R1", copy, "Copia"));
        s.borrarCategoria(copy);
        assertTrue(service().getCategorias().isEmpty());
    }

    @Test void cambiaClaveEnUsuarioPersistidoNoEnLaCopia() throws Exception {
        Service s = service();
        Usuario copy = new Usuario("111", null, Rol.ADMINISTRADOR);
        s.changePassword(copy, "111", "nueva");
        assertNotNull(service().login("111", "nueva"));
        assertNull(copy.getClave());
    }

    @Test void cancelaReservaPersistidaYNoConfiaEnDatosDeLaCopia() throws Exception {
        Service s = service();
        Funcionario f = s.getFuncionarios().get(0);
        Categoria c = s.guardarCategoria(null, "Sala");
        s.guardarRecurso(null, "R1", c, "Sala 1");
        Reserva original = s.reservar(f, "Reunión", LocalDate.now().plusDays(2),
                LocalTime.of(8, 0), LocalTime.of(9, 0), List.of(c));
        Reserva copy = new Reserva();
        copy.setId(original.getId());
        copy.setFuncionario(new Funcionario("otro", "Otro", "0000"));
        assertThrows(Exception.class, () -> s.cancelarReserva(copy, copy.getFuncionario()));
        s.cancelarReserva(copy, new Funcionario(f.getId(), "Copia", "0000"));
        assertEquals(EstadoReserva.CANCELADA, service().getReservas().get(0).getEstado());
    }
}
