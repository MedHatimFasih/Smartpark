package ma.emsi.smartpark.auth.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import java.util.Optional;
import ma.emsi.smartpark.auth.model.RefreshToken;
import ma.emsi.smartpark.auth.model.User;

/** Requêtes sur les jetons de renouvellement. */
@ApplicationScoped
public class RefreshTokenRepository {

    @PersistenceContext(unitName = "smartparkPU")
    private EntityManager em;

    public void add(RefreshToken token) {
        em.persist(token);
    }

    /** Verrouille la ligne : un même jeton envoyé deux fois en même temps ne sert qu'une fois. */
    public Optional<RefreshToken> findByHashForUpdate(String tokenHash) {
        return em.createQuery("SELECT t FROM RefreshToken t WHERE t.tokenHash = :hash", RefreshToken.class)
                .setParameter("hash", tokenHash)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .getResultList()
                .stream()
                .findFirst();
    }

    public void revokeAll(User user) {
        em.createQuery("UPDATE RefreshToken t SET t.revoked = TRUE WHERE t.user = :user")
                .setParameter("user", user)
                .executeUpdate();
    }
}
