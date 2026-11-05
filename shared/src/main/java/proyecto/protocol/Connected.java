package proyecto.protocol;

import java.io.Serializable;

/** Respuesta al saludo. ASYNC confirma el mismo sid; un rechazo no lo revela. */
public record Connected(String sid, Response.ErrorInfo error) implements Serializable {
    private static final long serialVersionUID = 1L;
    public Connected {
        if (error == null && (sid == null || sid.isBlank() || sid.length() > 128))
            throw new IllegalArgumentException("Falta sid");
        if (error != null && sid != null)
            throw new IllegalArgumentException("Un rechazo no incluye sid");
    }
    public static Connected accepted(String sid) { return new Connected(sid, null); }
    public static Connected rejected(String code, String message) {
        return new Connected(null, new Response.ErrorInfo(code, message));
    }
    @Override public String toString() {
        return error == null ? "Connected[accepted]" : "Connected[rejected, code=" + error.code() + "]";
    }
}
