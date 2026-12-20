package ma.emsi.smartpark.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import ma.emsi.smartpark.auth.model.RefreshToken;
import ma.emsi.smartpark.auth.model.Role;
import ma.emsi.smartpark.auth.model.User;
import ma.emsi.smartpark.auth.repository.RefreshTokenRepository;
import ma.emsi.smartpark.common.error.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TokenServiceTest {

    @Mock
    private JwtService jwt;

    @Mock
    private RefreshTokenRepository refreshTokens;

    @InjectMocks
    private TokenService service;

    private final User user = new User(new Role(), "sara@exemple.test", "hash", "Sara");

    @BeforeEach
    void prepare() {
        lenient().when(jwt.issue(any())).thenReturn("jwt");
        lenient().when(refreshTokens.findByHashForUpdate(anyString())).thenReturn(Optional.empty());
    }

    @Test
    void stockeSeulementLEmpreinteDuJetonDeRenouvellement() {
        Tokens tokens = service.issue(user);

        ArgumentCaptor<RefreshToken> saved = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokens).add(saved.capture());
        assertEquals("Bearer", tokens.tokenType());
        assertEquals(900, tokens.expiresIn());
        assertTrue(saved.getValue().getExpiresAt().isAfter(now().plusDays(7).minusMinutes(1)));
        assertEquals(PasswordHasher.sha256Hex(tokens.refreshToken()),
                org.junit.platform.commons.util.ReflectionUtils.tryToReadFieldValue(RefreshToken.class, "tokenHash", saved.getValue()).toOptional().orElseThrow());
    }

    @Test
    void renouvelerRevoqueLAncienJeton() {
        RefreshToken old = stored("ancien", now().plusDays(1));
        Tokens tokens = service.refresh("ancien");
        assertTrue(old.isRevoked());
        assertNotEquals("ancien", tokens.refreshToken());
    }

    @Test
    void refuseUnJetonRevoqueExpireInconnuOuDUnCompteDesactive() {
        stored("revoque", now().plusDays(1)).revoke();
        stored("expire", now().minusSeconds(1));
        assertInvalid("revoque");
        assertInvalid("expire");
        assertInvalid("inconnu");
        assertInvalid(null);

        RefreshToken disabled = stored("desactive", now().plusDays(1));
        user.setEnabled(false);
        assertInvalid("desactive");
        assertFalse(disabled.isRevoked());
    }

    private RefreshToken stored(String raw, LocalDateTime expiresAt) {
        RefreshToken token = new RefreshToken(user, PasswordHasher.sha256Hex(raw), expiresAt);
        when(refreshTokens.findByHashForUpdate(PasswordHasher.sha256Hex(raw))).thenReturn(Optional.of(token));
        return token;
    }

    private void assertInvalid(String raw) {
        assertEquals(401, assertThrows(BusinessException.class, () -> service.refresh(raw)).getHttpStatus());
    }

    private static LocalDateTime now() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }
}
