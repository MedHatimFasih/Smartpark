package ma.emsi.smartpark.auth.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import ma.emsi.smartpark.auth.model.AuditLog;
import ma.emsi.smartpark.auth.model.User;
import ma.emsi.smartpark.auth.repository.AuditLogRepository;
import ma.emsi.smartpark.auth.repository.UserRepository;
import ma.emsi.smartpark.common.error.BusinessException;

/** Vérifie une connexion, bloque le compte 15 min après 5 échecs de suite et écrit le journal d'audit. */
@ApplicationScoped
public class LoginService {

    static final int MAX_FAILURES = 5;
    static final int LOCK_MINUTES = 15;

    @Inject
    private UserRepository users;

    @Inject
    private AuditLogRepository audit;

    @Inject
    private LoginLimiter limiter;

    /** Compte connecté, ou vide si la connexion est refusée ; 429 après trop d'échecs depuis la même adresse. */
    @Transactional
    public Optional<User> login(String email, String password, String ipAddress, String device) {
        if (!limiter.tryAcquire(ipAddress, Instant.now())) {
            throw new BusinessException(429, "TOO_MANY_ATTEMPTS", "Trop de connexions ratées : réessayez dans "
                    + LoginLimiter.WINDOW.toMinutes() + " minutes");
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        User user = users.findByEmailForUpdate(email).orElse(null);
        String result = "FAILURE";
        String details = null;

        if (user == null) {
            // L'e-mail tapé n'est pas enregistré : ce peut être un mot de passe saisi dans le mauvais champ
            details = "Compte inconnu";
        } else if (!user.isEnabled()) {
            details = "Compte désactivé";
        } else if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(now)) {
            result = "LOCKED";
            details = "Compte déjà bloqué";
        } else if (PasswordHasher.matches(password, user.getPasswordHash())) {
            user.setFailedLogins(0);
            user.setLockedUntil(null);
            result = "SUCCESS";
            limiter.release(ipAddress);
        } else {
            user.setFailedLogins(user.getFailedLogins() + 1);
            details = "Mot de passe incorrect";
            if (user.getFailedLogins() >= MAX_FAILURES) {
                user.setFailedLogins(0);
                user.setLockedUntil(now.plusMinutes(LOCK_MINUTES));
                details = "Mot de passe incorrect, compte bloqué " + LOCK_MINUTES + " min";
            }
        }
        audit.add(new AuditLog(user, "LOGIN", result, ipAddress, device, details));
        return "SUCCESS".equals(result) ? Optional.of(user) : Optional.empty();
    }
}
