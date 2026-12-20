package ma.emsi.smartpark.auth.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import java.util.Optional;
import ma.emsi.smartpark.auth.model.PasswordReset;

/** Requêtes sur les demandes de réinitialisation. */
@ApplicationScoped
public class PasswordResetRepository {

    @PersistenceContext(unitName = "smartparkPU")
    private EntityManager em;

    public void add(PasswordReset reset) {
        em.persist(reset);
    }

    /** Verrouille la ligne : un lien cliqué deux fois en même temps ne sert qu'une fois. */
    public Optional<PasswordReset> findByHashForUpdate(String tokenHash) {
        return em.createQuery("SELECT r FROM PasswordReset r WHERE r.tokenHash = :hash", PasswordReset.class)
                .setParameter("hash", tokenHash)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .getResultList()
                .stream()
                .findFirst();
    }
}
