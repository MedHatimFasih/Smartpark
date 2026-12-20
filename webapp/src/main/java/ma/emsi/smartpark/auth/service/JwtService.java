package ma.emsi.smartpark.auth.service;

import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import jakarta.enterprise.context.ApplicationScoped;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import javax.crypto.SecretKey;
import ma.emsi.smartpark.auth.model.User;

/** Jeton d'accès de l'API : JWT signé HS256, valable 15 min, qui contient l'identifiant du compte. */
@ApplicationScoped
public class JwtService {

    public static final Duration ACCESS_TTL = Duration.ofMinutes(15);

    private final SecretKey key;

    public JwtService() {
        this(System.getenv("SMARTPARK_JWT_SECRET"));
    }

    /** base64Secret : au moins 32 octets encodés en Base64. */
    JwtService(String base64Secret) {
        // shortcut: sans SMARTPARK_JWT_SECRET, clé tirée au démarrage ; les jetons d'accès meurent au redémarrage. La définir au déploiement.
        key = base64Secret == null || base64Secret.isBlank()
                ? Jwts.SIG.HS256.key().build()
                : Keys.hmacShaKeyFor(Decoders.BASE64.decode(base64Secret));
    }

    public String issue(User user) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(String.valueOf(user.getId()))
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(ACCESS_TTL)))
                .signWith(key)
                .compact();
    }

    /** Identifiant du compte, ou vide si le jeton est faux, modifié ou expiré. */
    public Optional<Long> verify(String token) {
        try {
            return Optional.of(Long.valueOf(Jwts.parser().verifyWith(key).build()
                    .parseSignedClaims(token).getPayload().getSubject()));
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
