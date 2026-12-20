package ma.emsi.smartpark.auth.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.util.List;
import ma.emsi.smartpark.auth.model.AuditLog;
import ma.emsi.smartpark.auth.model.User;
import ma.emsi.smartpark.auth.repository.AuditLogRepository;
import ma.emsi.smartpark.auth.repository.UserRepository;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.contract.UserContext;

/** Gestion des comptes par l'administrateur. Chaque méthode revérifie le rôle, en plus de web.xml. */
@ApplicationScoped
public class AdminService {

    static final int AUDIT_PAGE = 200;

    @Inject
    private UserRepository users;

    @Inject
    private AuditLogRepository audit;

    @Inject
    private RegistrationService registration;

    @Inject
    private UserContext userContext;

    public List<User> users() {
        requireAdmin();
        return users.findAll();
    }

    /** Seuls les comptes gestionnaire et agent sont créés ici ; les conducteurs s'inscrivent eux-mêmes. */
    @Transactional
    public void createStaff(String fullName, String email, String password, RoleName role) {
        User admin = requireAdmin();
        if (role != RoleName.MANAGER && role != RoleName.AGENT) {
            throw new BusinessException(400, "VALIDATION", "Rôle autorisé : gestionnaire ou agent");
        }
        User created = registration.createAccount(fullName, email, password, role);
        log(admin, "CREATE_ACCOUNT", created.getEmail() + " (" + role + ")");
    }

    @Transactional
    public void setEnabled(long userId, boolean enabled) {
        User admin = requireAdmin();
        if (admin.getId() == userId) {
            throw new BusinessException(400, "VALIDATION", "Vous ne pouvez pas désactiver votre propre compte");
        }
        User user = find(userId);
        user.setEnabled(enabled);
        log(admin, enabled ? "ENABLE_ACCOUNT" : "DISABLE_ACCOUNT", user.getEmail());
    }

    @Transactional
    public void unlock(long userId) {
        User admin = requireAdmin();
        User user = find(userId);
        user.setLockedUntil(null);
        user.setFailedLogins(0);
        log(admin, "UNLOCK_ACCOUNT", user.getEmail());
    }

    public List<AuditLog> latestAudit() {
        requireAdmin();
        return audit.findLatest(AUDIT_PAGE);
    }

    private User requireAdmin() {
        if (userContext.currentRole() != RoleName.ADMIN) {
            throw new BusinessException(403, "FORBIDDEN", "Réservé à l'administrateur");
        }
        return find(userContext.currentUserId());
    }

    private User find(long userId) {
        return users.findById(userId).orElseThrow(() -> BusinessException.notFound("Compte introuvable"));
    }

    private void log(User admin, String action, String details) {
        audit.add(new AuditLog(admin, action, "SUCCESS", null, null, details));
    }
}
