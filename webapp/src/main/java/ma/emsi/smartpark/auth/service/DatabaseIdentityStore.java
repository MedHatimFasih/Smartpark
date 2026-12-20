package ma.emsi.smartpark.auth.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.security.enterprise.credential.Credential;
import jakarta.security.enterprise.credential.UsernamePasswordCredential;
import jakarta.security.enterprise.identitystore.CredentialValidationResult;
import jakarta.security.enterprise.identitystore.IdentityStore;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Set;
import ma.emsi.smartpark.auth.model.User;
import ma.emsi.smartpark.auth.repository.UserRepository;

/**
 * Vérifie l'e-mail et le mot de passe dans MySQL.
 * Base minimale. À ajouter dans M1 : compteur des échecs, verrouillage 15 min, AuditLog.
 */
@ApplicationScoped
public class DatabaseIdentityStore implements IdentityStore {

    @Inject
    private UserRepository users;

    @Override
    public CredentialValidationResult validate(Credential credential) {
        if (!(credential instanceof UsernamePasswordCredential login)) {
            return CredentialValidationResult.NOT_VALIDATED_RESULT;
        }
        User user = users.findByEmail(login.getCaller()).orElse(null);
        if (user == null || !user.isEnabled() || isLocked(user)
                || !PasswordHasher.matches(login.getPasswordAsString(), user.getPasswordHash())) {
            return CredentialValidationResult.INVALID_RESULT;
        }
        return new CredentialValidationResult(user.getEmail(), Set.of(user.getRole().getName().name()));
    }

    private boolean isLocked(User user) {
        return user.getLockedUntil() != null && user.getLockedUntil().isAfter(LocalDateTime.now(ZoneOffset.UTC));
    }
}
