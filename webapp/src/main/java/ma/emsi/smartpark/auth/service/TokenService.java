package ma.emsi.smartpark.auth.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import ma.emsi.smartpark.auth.model.RefreshToken;
import ma.emsi.smartpark.auth.model.User;
import ma.emsi.smartpark.auth.repository.RefreshTokenRepository;
import ma.emsi.smartpark.common.error.BusinessException;

/** Jetons de l'API : accès de 15 min et renouvellement de 7 jours, à usage unique et révocable. */
@ApplicationScoped
public class TokenService {

    static final Duration REFRESH_TTL = Duration.ofDays(7);

    @Inject
    private JwtService jwt;

    @Inject
    private RefreshTokenRepository refreshTokens;

    @Transactional
    public Tokens issue(User user) {
        String refreshToken = PasswordHasher.randomToken();
        refreshTokens.add(new RefreshToken(user, PasswordHasher.sha256Hex(refreshToken),
                LocalDateTime.now(ZoneOffset.UTC).plus(REFRESH_TTL)));
        return new Tokens(jwt.issue(user), "Bearer", JwtService.ACCESS_TTL.toSeconds(), refreshToken);
    }

    /** Remplace le jeton de renouvellement par une nouvelle paire ; l'ancien ne sert plus. */
    @Transactional
    public Tokens refresh(String refreshToken) {
        RefreshToken token = find(refreshToken)
                .filter(t -> !t.isRevoked() && t.getExpiresAt().isAfter(LocalDateTime.now(ZoneOffset.UTC)))
                .filter(t -> t.getUser().isEnabled())
                .orElseThrow(() -> new BusinessException(401, "INVALID_REFRESH_TOKEN", "Jeton de renouvellement invalide ou expiré"));
        token.revoke();
        return issue(token.getUser());
    }

    @Transactional
    public void revoke(String refreshToken) {
        find(refreshToken).ifPresent(RefreshToken::revoke);
    }

    private Optional<RefreshToken> find(String refreshToken) {
        return refreshToken == null || refreshToken.isBlank() ? Optional.empty()
                : refreshTokens.findByHashForUpdate(PasswordHasher.sha256Hex(refreshToken));
    }
}
