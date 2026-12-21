package ma.emsi.smartpark.access.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Optional;
import ma.emsi.smartpark.access.model.Direction;
import ma.emsi.smartpark.access.service.QrSigner.Payload;
import org.junit.jupiter.api.Test;

class QrSignerTest {

    private final QrSigner signer = new QrSigner(Base64.getEncoder().encodeToString(new byte[32]));
    private final Payload payload = new Payload(12, 3, Direction.EXIT, LocalDateTime.of(2026, 12, 21, 10, 30), QrSigner.newNonce());

    @Test
    void jetonSigneRelu() {
        assertEquals(Optional.of(payload), signer.verify(signer.sign(payload)));
    }

    @Test
    void saisieManuelleEnMinusculesAvecEspaces() {
        assertEquals(Optional.of(payload), signer.verify(" " + signer.sign(payload).toLowerCase().replace("-", "- ")));
    }

    @Test
    void chaqueCaractereModifieEstRefuse() {
        String token = signer.sign(payload);
        for (int i = 0; i < token.length(); i++) {
            char other = token.charAt(i) == '1' ? '2' : '1';
            String changed = token.substring(0, i) + other + token.substring(i + 1);
            assertTrue(signer.verify(changed).isEmpty(), changed);
        }
    }

    @Test
    void autreCleOuTexteQuelconqueRefuse() {
        assertTrue(new QrSigner(null).verify(signer.sign(payload)).isEmpty());
        for (String bad : new String[] {null, "", "bonjour", "1-1-E-1-1-1", "9".repeat(400)}) {
            assertTrue(signer.verify(bad).isEmpty());
        }
    }

    @Test
    void cleTropCourteRefusee() {
        assertThrows(IllegalStateException.class, () -> new QrSigner(Base64.getEncoder().encodeToString(new byte[16])));
    }
}
