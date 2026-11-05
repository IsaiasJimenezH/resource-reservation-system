package proyecto.logic;

import proyecto.data.Database;
import proyecto.data.UsuarioDao;

import java.io.BufferedReader;
import java.io.Console;
import java.io.IOException;
import java.io.InputStreamReader;
import java.sql.SQLException;
import java.util.Arrays;

public final class CrearAdministrador {
    public static final String ID_PREDETERMINADO = "111";
    public static final String CLAVE_PREDETERMINADA = "111";
    static final int MIN_CLAVE = 8;
    static final int MAX_CLAVE = 128;
    private static final int MAX_ID = 64;

    private CrearAdministrador() { }


    /** Garantiza las credenciales sencillas solicitadas para la demostración del proyecto. */
    public static void asegurarPredeterminado(Database db) {
        String hash = PasswordHasher.hash(CLAVE_PREDETERMINADA);
        try {
            db.transaction(c -> {
                new UsuarioDao(c).guardarAdministrador(ID_PREDETERMINADO, hash);
                return null;
            });
        } catch (SQLException e) {
            throw new IllegalStateException("No se pudo configurar el administrador predeterminado: "
                    + e.getMessage(), e);
        }
    }


    public static void crear(Database db, String id, String clave) {
        String idLimpio = validarId(id);
        validarClave(idLimpio, clave);
        String hash = PasswordHasher.hash(clave);
        try {
            db.transaction(c -> {
                UsuarioDao usuarios = new UsuarioDao(c);
                if (usuarios.existe(idLimpio)) {
                    throw new IllegalStateException("Ya existe un usuario con el ID '" + idLimpio
                            + "'. No se modificó nada.");
                }
                usuarios.insertar(idLimpio, hash, Rol.ADMINISTRADOR);
                return null;
            });
        } catch (SQLException e) {
            throw new IllegalStateException("No se pudo acceder a la base de datos (¿está MySQL encendido y "
                    + "database.properties configurado?): " + e.getMessage(), e);
        }
    }

    static String validarId(String id) {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("El ID es obligatorio");
        String limpio = id.trim();
        if (limpio.length() > MAX_ID)
            throw new IllegalArgumentException("El ID no puede superar " + MAX_ID + " caracteres");
        if (!limpio.matches("[A-Za-z0-9_-]+"))
            throw new IllegalArgumentException("El ID solo puede contener letras, números, guion y guion bajo");
        return limpio;
    }

    static void validarClave(String id, String clave) {
        if (clave == null || clave.isBlank()) throw new IllegalArgumentException("La clave es obligatoria");
        if (clave.length() < MIN_CLAVE)
            throw new IllegalArgumentException("La clave debe tener al menos " + MIN_CLAVE + " caracteres");
        if (clave.length() > MAX_CLAVE)
            throw new IllegalArgumentException("La clave no puede superar " + MAX_CLAVE + " caracteres");
        if (clave.equalsIgnoreCase(id))
            throw new IllegalArgumentException("La clave no puede ser igual al ID");
    }

    public static void main(String[] args) {
        if (args.length != 1) {
            System.err.println("Uso: CrearAdministrador <id-del-administrador>");
            System.exit(2);
        }
        try {
            Database db = Database.fromProperties();
            String clave = pedirClave();
            crear(db, args[0], clave);
            System.out.println("Administrador '" + args[0].trim() + "' creado. Ya puede iniciar sesión.");
        } catch (IllegalArgumentException | IllegalStateException e) {
            System.err.println("No se creó el administrador: " + e.getMessage());
            System.exit(1);
        }
    }

    private static String pedirClave() {
        Console consola = System.console();
        if (consola != null) {
            char[] primera = consola.readPassword("Clave del administrador (no se muestra): ");
            char[] segunda = consola.readPassword("Repita la clave: ");
            try {
                if (primera == null || segunda == null || !Arrays.equals(primera, segunda))
                    throw new IllegalArgumentException("Las dos claves no coinciden");
                return new String(primera);
            } finally {
                if (primera != null) Arrays.fill(primera, ' ');
                if (segunda != null) Arrays.fill(segunda, ' ');
            }
        }

        System.out.println("Aviso: esta ejecución no tiene consola segura; la clave se verá al escribirla.");
        try {
            BufferedReader entrada = new BufferedReader(new InputStreamReader(System.in));
            System.out.print("Clave del administrador: ");
            String primera = entrada.readLine();
            System.out.print("Repita la clave: ");
            String segunda = entrada.readLine();
            if (primera == null || !primera.equals(segunda))
                throw new IllegalArgumentException("Las dos claves no coinciden");
            return primera;
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo leer la clave", e);
        }
    }
}
