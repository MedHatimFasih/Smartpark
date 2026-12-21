package ma.emsi.smartpark.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import ma.emsi.smartpark.auth.model.AuditLog;
import ma.emsi.smartpark.auth.model.Role;
import ma.emsi.smartpark.auth.model.User;
import ma.emsi.smartpark.auth.repository.AuditLogRepository;
import ma.emsi.smartpark.auth.repository.UserRepository;
import ma.emsi.smartpark.common.error.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LoginServiceTest {

    private static final String EMAIL = "sara@exemple.test";
    private static final String HASH = PasswordHasher.hash("motdepasse");

    @Mock
    private UserRepository users;

    @Mock
    private AuditLogRepository audit;

    @Spy
    private LoginLimiter limiter = new LoginLimiter();

    @InjectMocks
    private LoginService service;

    private User user;

    @BeforeEach
    void prepare() {
        user = new User(new Role(), EMAIL, HASH, "Sara");
        lenient().when(users.findByEmailForUpdate(any())).thenReturn(Optional.empty());
        lenient().when(users.findByEmailForUpdate(EMAIL)).thenReturn(Optional.of(user));
    }

    @Test
    void connexionReussieRemetLeCompteurAZero() {
        fail(4);
        assertTrue(login("motdepasse"));
        assertEquals(0, user.getFailedLogins());
        assertEquals("SUCCESS", lastAudit().getResult());
        assertEquals("127.0.0.1", lastAudit().getIpAddress());
    }

    @Test
    void quatreEchecsNeBloquentPas() {
        fail(4);
        assertEquals(4, user.getFailedLogins());
        assertNull(user.getLockedUntil());
    }

    @Test
    void cinqEchecsBloquentQuinzeMinutesMemeAvecLeBonMotDePasse() {
        LocalDateTime before = now();
        fail(5);
        assertNotNull(user.getLockedUntil());
        assertTrue(!user.getLockedUntil().isBefore(before.plusMinutes(15))
                && !user.getLockedUntil().isAfter(now().plusMinutes(15)));

        assertTrue(!login("motdepasse"));
        assertEquals("LOCKED", lastAudit().getResult());
    }

    @Test
    void compteDebloqueApresLeDelaiAvecCinqNouveauxEssais() {
        fail(5);
        user.setLockedUntil(now().minusSeconds(1));
        fail(4);
        assertTrue(login("motdepasse"));
        assertNull(user.getLockedUntil());
    }

    @Test
    void compteInconnuRefuseEtJournaliseSansLeTexteSaisi() {
        assertTrue(service.login("inconnu@exemple.test", "x", "127.0.0.1", "test").isEmpty());
        assertNull(lastAudit().getUser());
        assertEquals("Compte inconnu", lastAudit().getDetails());
    }

    @Test
    void tropDEchecsDepuisUneAdresseBloqueCetteAdresseSeulement() {
        for (int i = 0; i < LoginLimiter.MAX_FAILURES - 1; i++) {
            service.login("inconnu" + i + "@exemple.test", "x", "127.0.0.1", "test");
        }
        assertTrue(login("motdepasse")); // une réussite ne compte pas
        service.login("inconnu@exemple.test", "x", "127.0.0.1", "test");
        BusinessException refused = assertThrows(BusinessException.class, () -> login("motdepasse"));
        assertEquals(429, refused.getHttpStatus());
        assertTrue(service.login(EMAIL, "motdepasse", "10.0.0.2", "test").isPresent());
    }

    @Test
    void lAdresseEstDebloqueeApresLaFenetre() {
        Instant start = Instant.now();
        LoginLimiter fresh = new LoginLimiter();
        for (int i = 0; i < LoginLimiter.MAX_FAILURES; i++) {
            assertTrue(fresh.tryAcquire("ip", start));
        }
        assertFalse(fresh.tryAcquire("ip", start));
        assertTrue(fresh.tryAcquire("ip", start.plus(LoginLimiter.WINDOW).plusSeconds(1)));
    }

    private boolean login(String password) {
        return service.login(EMAIL, password, "127.0.0.1", "test").isPresent();
    }

    private void fail(int times) {
        for (int i = 0; i < times; i++) {
            assertTrue(!login("mauvais"));
        }
    }

    private AuditLog lastAudit() {
        ArgumentCaptor<AuditLog> entry = ArgumentCaptor.forClass(AuditLog.class);
        verify(audit, atLeastOnce()).add(entry.capture());
        return entry.getValue();
    }

    private static LocalDateTime now() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }
}
