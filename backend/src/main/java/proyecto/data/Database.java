package proyecto.data;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;


public class Database {

    public static final String CONFIG_PROPERTY = "database.config";
    private static final String RESOURCE = "/database.properties";

    private final String url;
    private final String user;
    private final String password;

    public Database(String driver, String server, int port, String name, String user, String password) {
        if (driver != null && !driver.isBlank()) {
            try {
                Class.forName(driver.trim());
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException("No se encontró el driver JDBC: " + driver, e);
            }
        }
        this.url = "jdbc:mysql://" + server + ":" + port + "/" + name
                + "?useUnicode=true&characterEncoding=UTF-8";
        this.user = user;
        this.password = password == null ? "" : password;
    }


    public static Database fromProperties() {
        String ruta = System.getProperty(CONFIG_PROPERTY);
        Properties propiedades = new Properties();
        try (InputStream in = ruta != null ? Files.newInputStream(Path.of(ruta))
                : Database.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("No existe database.properties. Copie "
                        + "database.properties.example a database.properties y complete los valores.");
            }
            propiedades.load(in);
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo leer la configuración de la base de datos", e);
        }
        return fromProperties(propiedades);
    }

    public static Database fromProperties(Properties p) {
        int puerto;
        try {
            puerto = Integer.parseInt(requerido(p, "database_port"));
        } catch (NumberFormatException e) {
            throw new IllegalStateException("database_port debe ser un número");
        }
        return new Database(p.getProperty("database_driver"), requerido(p, "database_server"), puerto,
                requerido(p, "database_name"), requerido(p, "database_user"),
                p.getProperty("database_password", ""));
    }

    public Connection getConnection() throws SQLException {
        return DriverManager.getConnection(url, user, password);
    }

    private static String requerido(Properties p, String clave) {
        String valor = p.getProperty(clave);
        if (valor == null || valor.isBlank())
            throw new IllegalStateException("Falta '" + clave + "' en database.properties");
        return valor.trim();
    }
}