package ma.emsi.smartpark.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.util.Base64;
import java.util.Date;
import java.util.Optional;
import ma.emsi.smartpark.auth.model.User;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

    private static final String SECRET = Base64.getEncoder().encodeToString("cle-de-test-de-32-octets-minimum!".getBytes());

    private final JwtService service = new JwtService(SECRET);

    @Test
    void jetonValideRendLIdentifiant() {
        User user = mock(User.class);
        when(user.getId()).thenReturn(42L);
        assertEquals(Optional.of(42L), service.verify(service.issue(user)));
    }

    @Test
    void refuseUnJetonModifieSigneAilleursOuExpire() {
        User user = mock(User.class);
        when(user.getId()).thenReturn(42L);
        String token = service.issue(user);
        String[] parts = token.split("\\.");
        String forged = parts[0] + "." + Base64.getUrlEncoder().withoutPadding().encodeToString("{\"sub\":\"1\"}".getBytes()) + "." + parts[2];

        String expired = Jwts.builder().subject("42").expiration(new Date(System.currentTimeMillis() - 1000))
                .signWith(Keys.hmacShaKeyFor(Base64.getDecoder().decode(SECRET))).compact();

        assertTrue(service.verify(forged).isEmpty());
        assertTrue(new JwtService(null).verify(token).isEmpty());
        assertTrue(service.verify(expired).isEmpty());
        assertTrue(service.verify("pas-un-jeton").isEmpty());
    }
}
