package proyecto.protocol;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

/** Argumentos en el orden de ReservaService; null es válido para original y filtros. */
public record Request(int version, UUID id, Operation operation, Object[] arguments) implements Serializable {
    private static final long serialVersionUID = 1L;
    public static final int VERSION = 2;
    public Request {
        if (version != VERSION) throw new IllegalArgumentException("Versión de protocolo no soportada");
        Objects.requireNonNull(id);
        Objects.requireNonNull(operation);
        arguments = arguments.clone();
        operation.validate(arguments);
    }
    public Request(Operation operation, Object... arguments) {
        this(VERSION, UUID.randomUUID(), operation, arguments);
    }
    @Override public Object[] arguments() { return arguments.clone(); }
    // Evitar que un log accidental muestre claves enviadas como argumentos.
    @Override public String toString() { return "Request[" + id + ", " + operation + "]"; }
}
