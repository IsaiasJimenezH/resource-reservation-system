package proyecto.protocol;

import proyecto.logic.Reserva;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

/** Evento independiente de Response, emitido solo después de confirmar la transacción. */
public record ReservaCreada(UUID eventId, Reserva reserva) implements Serializable {
    private static final long serialVersionUID = 1L;
    public ReservaCreada { Objects.requireNonNull(eventId); Objects.requireNonNull(reserva); }
}
