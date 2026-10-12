package proyecto;

import org.junit.jupiter.api.Test;
import java.nio.file.*;
import java.util.regex.Pattern;
import static org.junit.jupiter.api.Assertions.*;

/** Evita reconectar accidentalmente una pantalla a Service/Data del backend. */
class ArchitectureTest {
    private final Path root = Path.of(System.getProperty("user.dir")).getParent();

    @Test void dependenciasYFuentesRespetanLaSeparacion() throws Exception {
        assertSources("frontend", "(?m)^import\\s+(?:java\\.sql\\.|javax\\.sql\\.|com\\.mysql\\.|proyecto\\.(?:data\\.|backend\\.|server\\.|logic\\.Service;))");
        assertSources("backend", "(?m)^import\\s+(?:javax\\.swing\\.|proyecto\\.(?:presentation\\.|proxy\\.|frontend\\.))");
        assertSources("shared", "(?m)^import\\s+(?:java\\.sql\\.|javax\\.sql\\.|javax\\.swing\\.|proyecto\\.(?:data\\.|backend\\.|frontend\\.|presentation\\.|proxy\\.))");
        String frontendPom = Files.readString(root.resolve("frontend/pom.xml"));
        assertFalse(frontendPom.contains("<artifactId>backend</artifactId>"));
        assertFalse(frontendPom.contains("mysql-connector"));
        assertFalse(Files.exists(root.resolve("frontend/src/main/resources/database.properties")));
    }

    private void assertSources(String module, String forbidden) throws Exception {
        Pattern pattern = Pattern.compile(forbidden);
        try (var paths = Files.walk(root.resolve(module + "/src/main/java"))) {
            for (Path path : paths.filter(p -> p.toString().endsWith(".java")).toList())
                assertFalse(pattern.matcher(Files.readString(path)).find(), "Dependencia prohibida: " + path);
        }
    }
}
