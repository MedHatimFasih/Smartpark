package ma.emsi.smartpark.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import ma.emsi.smartpark.auth.model.PasswordReset;
import ma.emsi.smartpark.auth.model.Role;
import ma.emsi.smartpark.auth.model.User;
import ma.emsi.smartpark.auth.repository.AuditLogRepository;
import ma.emsi.smartpark.auth.repository.PasswordResetRepository;
import ma.emsi.smartpark.auth.repository.RefreshTokenRepository;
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
class PasswordResetServiceTest {

    @Mock
    private UserRepository users;

    @Mock
    private PasswordResetRepository resets;

    @Mock
    private RefreshTokenRepository refreshTokens;

    @Mock
    private AuditLogRepository audit;

    @Spy
    private LoginLimiter limiter = new LoginLimiter();

    @InjectMocks
    private PasswordResetService service;

    private final User user = new User(new Role(), "sara@exemple.test", PasswordHasher.hash("ancien-mdp"), "Sara");

    @BeforeEach
    void prepare() {
        lenient().when(users.findByEmail(anyString())).thenReturn(Optional.empty());
        lenient().when(users.findByEmail("sara@exemple.test")).thenReturn(Optional.of(user));
        lenient().when(resets.findByHashForUpdate(anyString())).thenReturn(Optional.empty());
    }

    @Test
    void creeUnLienDeTrenteMinutesPourUnCompteConnu() {
        service.request(" Sara@Exemple.test ", "http://x/reset?token=", "ip");
        ArgumentCaptor<PasswordReset> saved = ArgumentCaptor.forClass(PasswordReset.class);
        verify(resets).add(saved.capture());
        LocalDateTime expires = saved.getValue().getExpiresAt();
        assertTrue(expires.isAfter(now().plusMinutes(29)) && expires.isBefore(now().plusMinutes(31)));
    }

    @Test
    void neFaitRienPourUnEmailInconnuOuUnCompteDesactive() {
        service.request("personne@exemple.test", "x", "ip");
        user.setEnabled(false);
        service.request("sara@exemple.test", "x", "ip");
        verify(resets, never()).add(any());
    }

    @Test
    void limiteLesDemandesParAdresseSansBloquerLaConnexion() {
        for (int i = 0; i < LoginLimiter.MAX_RESET_REQUESTS; i++) {
            service.request("sara@exemple.test", "x", "ip");
        }
        assertEquals(429, assertThrows(BusinessException.class, () -> service.request("sara@exemple.test", "x", "ip")).getHttpStatus());
        service.request("sara@exemple.test", "x", "autre");
        verify(resets, times(LoginLimiter.MAX_RESET_REQUESTS + 1)).add(any());
        assertFalse(limiter.isBlocked("ip"));
    }

    @Test
    void changeLeMotDePasseDebloqueEtNeSertQuUneFois() {
        PasswordReset reset = stored("lien", now().plusMinutes(10));
        user.setLockedUntil(now().plusMinutes(5));
        user.setFailedLogins(3);

        service.reset("lien", "nouveau-mdp");

        assertTrue(PasswordHasher.matches("nouveau-mdp", user.getPasswordHash()));
        assertNull(user.getLockedUntil());
        assertEquals(0, user.getFailedLogins());
        assertNotNull(reset.getUsedAt());
        verify(refreshTokens).revokeAll(user);
        assertInvalid("lien", "encore-un-mdp");
    }

    @Test
    void refuseUnLienExpireInconnuOuUnMotDePasseTropCourt() {
        stored("expire", now().minusSeconds(1));
        stored("valide", now().plusMinutes(10));
        assertInvalid("expire", "nouveau-mdp");
        assertInvalid("inconnu", "nouveau-mdp");
        assertInvalid(null, "nouveau-mdp");
        assertInvalid("valide", "court");
        assertTrue(PasswordHasher.matches("ancien-mdp", user.getPasswordHash()));
        verifyNoInteractions(refreshTokens);
    }

    private PasswordReset stored(String raw, LocalDateTime expiresAt) {
        PasswordReset reset = new PasswordReset(user, PasswordHasher.sha256Hex(raw), expiresAt);
        when(resets.findByHashForUpdate(PasswordHasher.sha256Hex(raw))).thenReturn(Optional.of(reset));
        return reset;
    }

    private void assertInvalid(String token, String password) {
        assertEquals(400, assertThrows(BusinessException.class, () -> service.reset(token, password)).getHttpStatus());
    }

    private static LocalDateTime now() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }
}
