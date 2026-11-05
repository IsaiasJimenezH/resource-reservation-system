package proyecto.logic;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

public final class PasswordHasher {
    private static final String ALGORITMO = "PBKDF2WithHmacSHA256";
    private static final String PREFIJO = "pbkdf2_sha256";
    private static final int ITERACIONES = 210_000;
    private static final int MAX_ITERACIONES = 5_000_000;
    private static final int SALT_BYTES = 16;
    private static final int HASH_BITS = 256;
    private static final SecureRandom RANDOM = new SecureRandom();

    private PasswordHasher() { }

    public static String hash(String clave) {
        if (clave == null || clave.isEmpty())
            throw new IllegalArgumentException("La clave no puede estar vacía");
        byte[] salt = new byte[SALT_BYTES];
        RANDOM.nextBytes(salt);
        byte[] hash = derivar(clave.toCharArray(), salt, ITERACIONES, HASH_BITS);
        return String.join("$", PREFIJO, String.valueOf(ITERACIONES), base64(salt), base64(hash));
    }


    public static boolean verify(String clave, String almacenado) {
        if (clave == null || almacenado == null) return false;
        String[] partes = almacenado.split("\\$");
        if (partes.length != 4 || !PREFIJO.equals(partes[0])) return false;
        try {
            int iteraciones = Integer.parseInt(partes[1]);
            byte[] salt = Base64.getDecoder().decode(partes[2]);
            byte[] esperado = Base64.getDecoder().decode(partes[3]);
            if (iteraciones < 1 || iteraciones > MAX_ITERACIONES || esperado.length == 0) return false;
            byte[] calculado = derivar(clave.toCharArray(), salt, iteraciones, esperado.length * 8);
            return MessageDigest.isEqual(esperado, calculado); // comparación en tiempo constante
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static byte[] derivar(char[] clave, byte[] salt, int iteraciones, int bits) {
        PBEKeySpec spec = new PBEKeySpec(clave, salt, iteraciones, bits);
        try {
            return SecretKeyFactory.getInstance(ALGORITMO).generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("PBKDF2 no está disponible en esta JVM", e);
        } finally {
            spec.clearPassword();
        }
    }

    private static String base64(byte[] datos) {
        return Base64.getEncoder().encodeToString(datos);
    }
}