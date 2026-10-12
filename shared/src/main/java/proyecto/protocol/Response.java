package proyecto.protocol;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

public record Response(UUID requestId, Object result, ErrorInfo error) implements Serializable {
    private static final long serialVersionUID = 1L;
    public Response {
        Objects.requireNonNull(requestId);
        if (error != null && result != null) throw new IllegalArgumentException("Respuesta ambigua");
    }
    public static Response success(UUID id, Object result) { return new Response(id, result, null); }
    public static Response failure(UUID id, String code, String message) {
        return new Response(id, null, new ErrorInfo(code, message));
    }
    public record ErrorInfo(String code, String message) implements Serializable {
        private static final long serialVersionUID = 1L;
        public ErrorInfo { Objects.requireNonNull(code); Objects.requireNonNull(message); }
    }
}
