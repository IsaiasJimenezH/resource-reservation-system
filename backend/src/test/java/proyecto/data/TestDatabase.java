package proyecto.data;

import org.junit.jupiter.api.Assumptions;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Properties;
import java.util.UUID;


public final class TestDatabase implements AutoCloseable {
    private static final String PREFIJO = "reservas_it_";
    private static final String DRIVER = "com.mysql.cj.jdbc.Driver";
    private static final int TABLAS_ESPERADAS = 7;

    private final String esquema;
    private final String server;
    private final int port;
    private final String user;
    private final String password;
    private final Database database;

    private TestDatabase(String esquema, String server, int port, String user, String password) {
        this.esquema = esquema;
        this.server = server;
        this.port = port;
        this.user = user;
        this.password = password;
        this.database = new Database(DRIVER, server, port, esquema, user, password);
    }

    public static TestDatabase crear() throws Exception {
        Properties config = configuracion();
        if (config == null) {
            if ("true".equalsIgnoreCase(System.getenv("REQUIRE_MYSQL_IT"))) {
                throw new IllegalStateException("REQUIRE_MYSQL_IT=true pero falta la configuración de MySQL para pruebas");
            }
            Assumptions.abort("Sin configuración de MySQL para pruebas (database-it.properties): prueba omitida");
        }
        TestDatabase prueba = new TestDatabase(
                PREFIJO + UUID.randomUUID().toString().replace("-", "").substring(0, 12),
                config.getProperty("database_server", "localhost"),
                Integer.parseInt(config.getProperty("database_port", "3306")),
                config.getProperty("database_user"),
                config.getProperty("database_password", ""));
        try {
            prueba.crearEsquema();
        } catch (Exception e) {
            prueba.eliminarEsquema();
            throw e;
        }
        return prueba;
    }


    public Database database() {
        return database;
    }

    public String esquema() {
        return esquema;
    }

    @Override
    public void close() throws SQLException {
        eliminarEsquema();
    }

    private void crearEsquema() throws Exception {
        String script = leerScript();
        try (Connection admin = conexionAdmin(); Statement st = admin.createStatement()) {
            st.execute("CREATE DATABASE `" + esquema + "` CHARACTER SET utf8mb4 COLLATE utf8mb4_bin");
            st.execute("USE `" + esquema + "`");
            st.execute(script);
            try (ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM information_schema.tables "
                    + "WHERE table_schema = '" + esquema + "'")) {
                rs.next();
                if (rs.getInt(1) != TABLAS_ESPERADAS)
                    throw new IllegalStateException("reservas.sql creó " + rs.getInt(1)
                            + " tablas; se esperaban " + TABLAS_ESPERADAS);
            }
        }
    }

    private void eliminarEsquema() throws SQLException {
        if (!esquema.startsWith(PREFIJO)) throw new IllegalStateException("Esquema no desechable: " + esquema);
        try (Connection admin = conexionAdmin(); Statement st = admin.createStatement()) {
            st.execute("DROP DATABASE IF EXISTS `" + esquema + "`");
        }
    }

    private Connection conexionAdmin() throws SQLException {
        return DriverManager.getConnection("jdbc:mysql://" + server + ":" + port
                + "/?allowMultiQueries=true&useUnicode=true&characterEncoding=UTF-8", user, password);
    }


    private static String leerScript() throws IOException {
        for (String candidato : new String[]{System.getProperty("reservas.sql", ""),
                "../database/reservas.sql", "database/reservas.sql"}) {
            if (candidato.isBlank()) continue;
            Path ruta = Path.of(candidato);
            if (Files.exists(ruta)) {
                String sql = Files.readString(ruta, StandardCharsets.UTF_8);
                return sql.replaceFirst("(?s)CREATE DATABASE.*?;", "").replace("USE SistemaReservas;", "");
            }
        }
        throw new IOException("No se encontró database/reservas.sql (use -Dreservas.sql=ruta)");
    }

    private static Properties configuracion() throws IOException {
        String usuarioEnv = System.getenv("IT_DB_USER");
        if (usuarioEnv != null && !usuarioEnv.isBlank()) {
            Properties p = new Properties();
            p.setProperty("database_user", usuarioEnv);
            p.setProperty("database_password", System.getenv().getOrDefault("IT_DB_PASSWORD", ""));
            p.setProperty("database_server", System.getenv().getOrDefault("IT_DB_SERVER", "localhost"));
            p.setProperty("database_port", System.getenv().getOrDefault("IT_DB_PORT", "3306"));
            return p;
        }
        try (InputStream in = TestDatabase.class.getResourceAsStream("/database-it.properties")) {
            if (in == null) return null;
            Properties p = new Properties();
            p.load(in);
            return p.getProperty("database_user") == null ? null : p;
        }
    }
}