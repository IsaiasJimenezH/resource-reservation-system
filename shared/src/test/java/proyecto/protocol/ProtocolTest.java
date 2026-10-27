package proyecto.protocol;

import org.junit.jupiter.api.Test;
import proyecto.logic.*;
import java.io.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ProtocolTest {
    @Test void cadaOperacionCorrespondeAUnMetodoDelContrato() throws Exception {
        Set<String> methods = new HashSet<>();
        for (Operation op : Operation.values()) {
            assertNotNull(ReservaService.class.getMethod(op.method(), op.parameterTypes()));
            assertTrue(methods.add(op.method()));
        }
        assertEquals(ReservaService.class.getDeclaredMethods().length, methods.size());
    }

    @Test void requestValidaVersionTiposYCantidadSinRevelarClaves() {
        Object[] args = {"111", "secreto-de-prueba"};
        Request request = new Request(Operation.LOGIN, args);
        args[0] = "modificado";
        request.arguments()[0] = "tambien-modificado";
        assertEquals("111", request.arguments()[0]);
        assertFalse(request.toString().contains("secreto-de-prueba"));
        assertThrows(IllegalArgumentException.class, () -> new Request(Operation.LOGIN, "111"));
        assertThrows(IllegalArgumentException.class, () -> new Request(Operation.LOGIN, 111, "clave"));
        assertThrows(IllegalArgumentException.class,
                () -> new Request(1, UUID.randomUUID(), Operation.GET_RECURSOS, new Object[0]));
        assertDoesNotThrow(() -> new Request(Operation.BUSCAR_RECURSOS, null, ""));
    }

    @Test void reservaYEventoViajanCompletosPeroSinClave() throws Exception {
        Funcionario f = new Funcionario("222", "María", "88889999");
        f.setClave("no-debe-viajar");
        Categoria c = new Categoria("CAT-000001", "Sala");
        Reserva reserva = new Reserva("RES-000001", f, "Reunión", LocalDate.of(2030, 1, 2),
                LocalTime.of(8, 0), LocalTime.of(9, 0),
                new ArrayList<>(List.of(new Recurso("R1", c, "Sala 1"))), EstadoReserva.ACTIVA);
        ReservaCreada event = new ReservaCreada(UUID.randomUUID(), reserva);
        ReservaCreada copy = roundTrip(event);
        assertEquals(event.eventId(), copy.eventId());
        assertEquals(reserva.getFecha(), copy.reserva().getFecha());
        assertEquals(reserva.getHoraInicio(), copy.reserva().getHoraInicio());
        assertEquals("Sala", copy.reserva().getRecursos().get(0).getCategoria().getDescripcion());
        assertEquals("María", copy.reserva().getFuncionario().getNombre());
        assertNull(copy.reserva().getFuncionario().getClave());
        assertEquals("no-debe-viajar", f.getClave());
        assertNull(roundTrip(new Usuario("111", "privada", Rol.ADMINISTRADOR)).getClave());
    }

    @Test void mensajesConservanCorrelacionYErrores() throws Exception {
        Request request = new Request(Operation.LOGIN, "111", "clave-explicita");
        Request copy = roundTrip(request);
        assertEquals(request.id(), copy.id());
        assertEquals("clave-explicita", copy.arguments()[1]);
        Response response = roundTrip(Response.failure(request.id(), "AUTH", "Ingreso inválido"));
        assertEquals(request.id(), response.requestId());
        assertEquals("AUTH", response.error().code());
        assertNull(response.result());
        assertThrows(IllegalArgumentException.class, () -> new Response(request.id(), "dato", response.error()));
    }

    @SuppressWarnings("unchecked")
    private <T> T roundTrip(T value) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) { out.writeObject(value); }
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            return (T) in.readObject();
        }
    }
}
