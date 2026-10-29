package proyecto.server;

import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;

/** Lista blanca de clases deserializables desde la red. */
public final class ProtocolFilter {

    private static final String PATTERN = String.join(";",
            "maxdepth=20", "maxrefs=100000", "maxarray=100000",
            "proyecto.logic.*", "proyecto.protocol.*",
            "java.util.*", "java.time.*",
            "java.lang.String", "java.lang.Integer", "java.lang.Long",
            "java.lang.Double", "java.lang.Boolean", "java.lang.Number",
            "java.lang.Enum", "java.lang.Record", "java.lang.Object",
            "!*");

    public static final ObjectInputFilter FILTER =
            ObjectInputFilter.Config.createFilter(PATTERN);

    private ProtocolFilter() { }

    /** Llamar justo después de crear el ObjectInputStream y antes de readObject(). */
    public static void apply(ObjectInputStream in) {
        ObjectInputStream stream = in;
        stream.setObjectInputFilter(FILTER);
    }
}