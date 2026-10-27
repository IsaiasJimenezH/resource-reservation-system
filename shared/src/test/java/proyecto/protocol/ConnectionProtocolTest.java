package proyecto.protocol;

import org.junit.jupiter.api.Test;
import java.io.*;
import static org.junit.jupiter.api.Assertions.*;

class ConnectionProtocolTest {
    @Test void saludosViajanConTipoYSesion() throws Exception {
        Connect sync = copy(Connect.sync());
        assertEquals(Channel.SYNC, sync.channel());
        assertNull(sync.sid());
        assertEquals(2, sync.version());
        Connected accepted = copy(Connected.accepted("sid-de-prueba"));
        Connect async = copy(Connect.async(accepted.sid()));
        assertEquals(Channel.ASYNC, async.channel());
        assertEquals(accepted.sid(), async.sid());
        assertNull(accepted.error());
    }
    @Test void rechazaEstadosInvalidosYVersionAnterior() {
        assertThrows(IllegalArgumentException.class, () -> new Connect(1, Channel.SYNC, null));
        assertThrows(IllegalArgumentException.class, () -> new Connect(2, Channel.SYNC, "ajeno"));
        assertThrows(IllegalArgumentException.class, () -> Connect.async(null));
        assertThrows(IllegalArgumentException.class, () -> Connect.async(" "));
        assertThrows(IllegalArgumentException.class, () -> Connect.async("x".repeat(129)));
        assertThrows(IllegalArgumentException.class, () -> Connected.accepted(""));
        assertThrows(IllegalArgumentException.class, () -> new Connected("sid",
                new Response.ErrorInfo("AUTH", "No autorizado")));
    }
    @Test void erroresViajanSinSidYLogsNoLoExponen() throws Exception {
        Connected rejected = copy(Connected.rejected("AUTH", "Sesión no válida"));
        assertNull(rejected.sid());
        assertEquals("AUTH", rejected.error().code());
        assertFalse(Connect.async("secreto").toString().contains("secreto"));
        assertFalse(Connected.accepted("secreto").toString().contains("secreto"));
    }
    @SuppressWarnings("unchecked")
    private <T> T copy(T value) throws Exception {
        var bytes = new ByteArrayOutputStream();
        try (var out = new ObjectOutputStream(bytes)) { out.writeObject(value); }
        try (var in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            return (T) in.readObject();
        }
    }
}
