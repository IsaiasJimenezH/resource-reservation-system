package proyecto.proxy;

import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;

final class ProtocolFilter {

    private static final String PATTERN = String.join(";",
            "maxdepth=20", "maxrefs=100000", "maxarray=100000",
            "proyecto.logic.*", "proyecto.protocol.*",
            "java.util.*", "java.time.*",
            "java.lang.String", "java.lang.Integer", "java.lang.Long",
            "java.lang.Double", "java.lang.Boolean", "java.lang.Number",
            "java.lang.Enum", "java.lang.Record", "java.lang.Object",
            "!*");

    static final ObjectInputFilter FILTER = ObjectInputFilter.Config.createFilter(PATTERN);

    private ProtocolFilter() { }

    static void apply(ObjectInputStream in) {
        in.setObjectInputFilter(FILTER);
    }
}