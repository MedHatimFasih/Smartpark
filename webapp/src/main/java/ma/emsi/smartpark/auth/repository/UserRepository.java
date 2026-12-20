package ma.emsi.smartpark.auth.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import ma.emsi.smartpark.auth.model.User;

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
