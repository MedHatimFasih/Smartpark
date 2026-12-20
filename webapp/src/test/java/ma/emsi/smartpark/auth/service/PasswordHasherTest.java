package ma.emsi.smartpark.auth.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PasswordHasherTest {

    @Test
    void motDePasseHacheEtVerifie() {
        String hash = PasswordHasher.hash("exemple-test");
        assertNotEquals("exemple-test", hash);
        assertTrue(PasswordHasher.matches("exemple-test", hash));
        assertFalse(PasswordHasher.matches("autre", hash));
    }
}
