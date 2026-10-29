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

    @Test void pantallasConRedDeclaranTrabajoEnSegundoPlano() throws Exception {
        for (String pantalla : new String[]{"login", "actividades", "calendarizacion",
                "estadisticas", "reservas", "categorias", "funcionarios", "recursos"}) {
            Path controller = root.resolve("frontend/src/main/java/proyecto/presentation/")
                    .resolve(pantalla).resolve("Controller.java");
            String source = Files.readString(controller);
            assertTrue(source.contains("SwingWorker"),
                    "La pantalla puede bloquear el EDT: " + pantalla);
            assertFalse(source.matches("(?s).*model\\.set(?:List|Categories|Categorias)\\(service\\..*"),
                    "La pantalla publica una consulta directa en el EDT: " + pantalla);
        }
    }

    private void assertSources(String module, String forbidden) throws Exception {
        Pattern pattern = Pattern.compile(forbidden);
        try (var paths = Files.walk(root.resolve(module + "/src/main/java"))) {
            for (Path path : paths.filter(p -> p.toString().endsWith(".java")).toList())
                assertFalse(pattern.matcher(Files.readString(path)).find(), "Dependencia prohibida: " + path);
        }
    }
}
