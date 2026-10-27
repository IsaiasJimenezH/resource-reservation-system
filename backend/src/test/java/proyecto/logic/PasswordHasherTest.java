package proyecto.logic;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PasswordHasherTest {
    @Test
    void noGuardaLaClaveEnTextoPlano() {
        String hash = PasswordHasher.hash("claveSecreta");
        assertFalse(hash.contains("claveSecreta"));
        assertTrue(hash.startsWith("pbkdf2_sha256$"));
        assertTrue(hash.length() < 255, "debe caber en usuario.clave VARCHAR(255)");
    }

    @Test
    void verificaClaveCorrectaEIncorrecta() {
        String hash = PasswordHasher.hash("miClave");
        assertTrue(PasswordHasher.verify("miClave", hash));
        assertFalse(PasswordHasher.verify("otraClave", hash));
    }

    @Test
    void dosHashesDeLaMismaClaveSonDistintos() {
        assertNotEquals(PasswordHasher.hash("igual"), PasswordHasher.hash("igual"));
    }

    @Test
    void rechazaFormatosInvalidosSinLanzarError() {
        assertFalse(PasswordHasher.verify("111", "111"));
        assertFalse(PasswordHasher.verify("x", "a$b$c$d"));
        assertFalse(PasswordHasher.verify("x", "pbkdf2_sha256$abc$!!$!!"));
        assertFalse(PasswordHasher.verify(null, PasswordHasher.hash("x")));
        assertFalse(PasswordHasher.verify("x", null));
    }

    @Test
    void noAceptaClaveVacia() {
        assertThrows(IllegalArgumentException.class, () -> PasswordHasher.hash(""));
        assertThrows(IllegalArgumentException.class, () -> PasswordHasher.hash(null));
    }
}