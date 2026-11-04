package proyecto.server;

import org.junit.jupiter.api.Test;
import proyecto.protocol.Operation;
import proyecto.protocol.Request;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InvalidClassException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProtocolFilterTest {

    private static byte[] serializar(Object objeto) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream salida = new ObjectOutputStream(bytes)) {
            salida.writeObject(objeto);
        }
        return bytes.toByteArray();
    }

    /** Lee un objeto igual que lo hace el servidor: con el filtro instalado. */
    private static Object leerConFiltro(byte[] datos) throws Exception {
        try (ObjectInputStream entrada = new ObjectInputStream(new ByteArrayInputStream(datos))) {
            ProtocolFilter.apply(entrada);
            return entrada.readObject();
        }
    }

    @Test
    void aceptaUnRequestSencillo() throws Exception {
        Request original = new Request(Operation.LOGIN, "admin", "clave");

        Request leido = (Request) leerConFiltro(serializar(original));

        assertEquals(original.id(), leido.id());
        assertEquals(Operation.LOGIN, leido.operation());
    }

    @Test
    void aceptaFechasHorasYListas() throws Exception {
        Request original = new Request(Operation.CALENDARIZAR_RECURSOS, LocalDate.of(2030, 1, 1),
                new ArrayList<>(), new ArrayList<>(List.of(LocalTime.of(8, 0))));

        Request leido = (Request) leerConFiltro(serializar(original));

        assertEquals(LocalDate.of(2030, 1, 1), leido.arguments()[0]);
        assertEquals(LocalTime.of(8, 0), ((List<?>) leido.arguments()[2]).get(0));
    }

    @Test
    void rechazaUnaClaseQueNoEstaEnLaListaBlanca() throws Exception {
        byte[] datos = serializar(new File("/tmp/x"));

        assertThrows(InvalidClassException.class, () -> leerConFiltro(datos));
    }

    @Test
    void rechazaUnaClasePeligrosaEscondidaDentroDeUnaLista() throws Exception {
        byte[] datos = serializar(new ArrayList<>(List.of("texto", new File("/tmp/x"))));

        assertThrows(InvalidClassException.class, () -> leerConFiltro(datos));
    }
}