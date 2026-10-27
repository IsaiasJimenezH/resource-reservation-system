package proyecto.protocol;

import java.io.Serializable;
import java.util.Objects;

/** Primer objeto enviado por cada socket, antes de cualquier Request. */
public record Connect(int version, Channel channel, String sid) implements Serializable {
    private static final long serialVersionUID = 1L;
    public Connect {
        if (version != Request.VERSION) throw new IllegalArgumentException("Versión no soportada");
        Objects.requireNonNull(channel);
        if (channel == Channel.SYNC && sid != null)
            throw new IllegalArgumentException("SYNC crea una sesión nueva");
        if (channel == Channel.ASYNC && (sid == null || sid.isBlank() || sid.length() > 128))
            throw new IllegalArgumentException("ASYNC requiere un sid válido");
    }
    public static Connect sync() { return new Connect(Request.VERSION, Channel.SYNC, null); }
    public static Connect async(String sid) { return new Connect(Request.VERSION, Channel.ASYNC, sid); }
    @Override public String toString() { return "Connect[" + channel + ", version=" + version + "]"; }
}
