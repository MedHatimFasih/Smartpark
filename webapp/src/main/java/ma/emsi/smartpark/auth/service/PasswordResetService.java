package ma.emsi.smartpark.auth.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.transaction.Transactional;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.Optional;
import java.util.logging.Logger;
import ma.emsi.smartpark.auth.model.AuditLog;
import ma.emsi.smartpark.auth.model.PasswordReset;
import ma.emsi.smartpark.auth.model.User;
import ma.emsi.smartpark.auth.repository.AuditLogRepository;
import ma.emsi.smartpark.auth.repository.PasswordResetRepository;
import ma.emsi.smartpark.auth.repository.RefreshTokenRepository;
import ma.emsi.smartpark.auth.repository.UserRepository;
import ma.emsi.smartpark.common.error.BusinessException;

/** Mot de passe oublié : lien à usage unique valable 30 min. En V1, l'e-mail est simulé dans le journal du serveur. */
@ApplicationScoped
public class PasswordResetService {

    static final Duration TTL = Duration.ofMinutes(30);
    private static final Logger LOG = Logger.getLogger(PasswordResetService.class.getName());

    @Inject
    private UserRepository users;

    @Inject
    private PasswordResetRepository resets;

    @Inject
    private RefreshTokenRepository refreshTokens;

    @Inject
    private AuditLogRepository audit;

    @Inject
    private LoginLimiter limiter;

    /** Ne dit jamais si l'e-mail existe : la réponse est la même dans tous les cas. 429 après trop de demandes de la même adresse IP. */
    @Transactional
    public void request(String email, String resetUrl, String ipAddress) {
        if (!limiter.tryAcquireReset(ipAddress, Instant.now())) {
            throw new BusinessException(429, "TOO_MANY_ATTEMPTS", "Trop de demandes : réessayez dans " + LoginLimiter.WINDOW.toMinutes() + " minutes");
        }
        String normalized = email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
        users.findByEmail(normalized).filter(User::isEnabled).ifPresent(user -> {
            String token = PasswordHasher.randomToken();
            resets.add(new PasswordReset(user, PasswordHasher.sha256Hex(token), now().plus(TTL)));
            // shortcut: e-mail simulé (V1) ; le lien est lisible dans server.log. Brancher un vrai envoi avant la production.
            LOG.info(() -> "E-mail simulé à " + user.getEmail() + " : " + resetUrl + token);
            audit.add(new AuditLog(user, "PASSWORD_RESET_REQUEST", "SUCCESS", null, null, null));
        });
    }

    /** Change le mot de passe, débloque le compte et coupe les sessions de l'API. */
    @Transactional
    public void reset(String token, String newPassword) {
        LocalDateTime now = now();
        Optional<PasswordReset> found = token == null || token.isBlank() ? Optional.empty()
                : resets.findByHashForUpdate(PasswordHasher.sha256Hex(token));
        PasswordReset reset = found
                .filter(r -> r.getUsedAt() == null && r.getExpiresAt().isAfter(now))
                .orElseThrow(() -> new BusinessException(400, "INVALID_RESET_TOKEN", "Lien invalide, expiré ou déjà utilisé"));
        RegistrationService.checkPassword(newPassword);

        User user = reset.getUser();
        user.setPasswordHash(PasswordHasher.hash(newPassword));
        user.setFailedLogins(0);
        user.setLockedUntil(null);
        reset.markUsed(now);
        refreshTokens.revokeAll(user);
        audit.add(new AuditLog(user, "PASSWORD_RESET", "SUCCESS", null, null, null));
    }

    /** Adresse de la page de réinitialisation, sans le jeton. */
    public static String resetUrl(HttpServletRequest request) {
        // shortcut: construite depuis l'en-tête Host de la requête ; fixer l'adresse publique en configuration avant la production
        return request.getScheme() + "://" + request.getServerName() + ":" + request.getServerPort()
                + request.getContextPath() + "/reset-password.xhtml?token=";
    }

    private static LocalDateTime now() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }
}
