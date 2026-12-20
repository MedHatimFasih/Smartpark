package ma.emsi.smartpark.auth.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import ma.emsi.smartpark.auth.model.Role;
import ma.emsi.smartpark.auth.model.User;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.error.BusinessException;

/** Requêtes sur les comptes. */
@ApplicationScoped
public class UserRepository {

    @PersistenceContext(unitName = "smartparkPU")
    private EntityManager em;

    public Optional<User> findByEmail(String email) {
        return em.createQuery("SELECT u FROM User u WHERE u.email = :email", User.class)
                .setParameter("email", email)
                .getResultList()
                .stream()
                .findFirst();
    }

    /** Verrouille la ligne : des essais de connexion simultanés sont comptés un par un. */
    public Optional<User> findByEmailForUpdate(String email) {
        return em.createQuery("SELECT u FROM User u WHERE u.email = :email", User.class)
                .setParameter("email", email)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .getResultList()
                .stream()
                .findFirst();
    }

    public Role findRole(RoleName name) {
        return em.createQuery("SELECT r FROM Role r WHERE r.name = :name", Role.class)
                .setParameter("name", name)
                .getSingleResult();
    }

    /** Enregistre un compte. E-mail déjà utilisé, même par une inscription simultanée : erreur 409. */
    public void add(User user) {
        try {
            em.persist(user);
            em.flush();
        } catch (PersistenceException e) {
            for (Throwable cause = e; cause != null; cause = cause.getCause()) {
                if (cause instanceof SQLIntegrityConstraintViolationException) {
                    throw emailTaken();
                }
            }
            throw e;
        }
    }

    public static BusinessException emailTaken() {
        return BusinessException.conflict("EMAIL_TAKEN", "Un compte existe déjà avec cet e-mail");
    }

    public Set<Long> findAssignedParkingIds(long userId) {
        Set<Long> ids = new HashSet<>();
        for (Object value : em.createNativeQuery("SELECT parking_id FROM parking_staff WHERE user_id = ?1")
                .setParameter(1, userId)
                .getResultList()) {
            ids.add(((Number) value).longValue());
        }
        return ids;
    }
}
