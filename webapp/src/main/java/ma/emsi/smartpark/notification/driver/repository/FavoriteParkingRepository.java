package ma.emsi.smartpark.notification.driver.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.LocalDateTime;
import java.util.List;

/** Parkings favoris des conducteurs (table favorite_parking). */
@ApplicationScoped
public class FavoriteParkingRepository {

    @PersistenceContext(unitName = "smartparkPU")
    private EntityManager em;

    public long count(long userId) {
        return ((Number) em.createNativeQuery("SELECT COUNT(*) FROM favorite_parking WHERE user_id = ?1")
                .setParameter(1, userId).getSingleResult()).longValue();
    }

    public List<Long> parkingIds(long userId) {
        return ids(em.createNativeQuery("SELECT parking_id FROM favorite_parking WHERE user_id = ?1 ORDER BY id")
                .setParameter(1, userId).getResultList());
    }

    public List<Long> allParkingIds() {
        return ids(em.createNativeQuery("SELECT DISTINCT parking_id FROM favorite_parking").getResultList());
    }

    /** Vrai si le parking existe et que le favori est en base (ajouté maintenant ou avant). */
    public boolean add(long userId, long parkingId, LocalDateTime now) {
        // INSERT IGNORE ignore aussi un parking inexistant : on revérifie ensuite
        em.createNativeQuery("INSERT IGNORE INTO favorite_parking (user_id, parking_id, was_full, created_at) VALUES (?1, ?2, FALSE, ?3)")
                .setParameter(1, userId).setParameter(2, parkingId).setParameter(3, now).executeUpdate();
        return ((Number) em.createNativeQuery("SELECT COUNT(*) FROM favorite_parking WHERE user_id = ?1 AND parking_id = ?2")
                .setParameter(1, userId).setParameter(2, parkingId).getSingleResult()).longValue() > 0;
    }

    public boolean remove(long userId, long parkingId) {
        return em.createNativeQuery("DELETE FROM favorite_parking WHERE user_id = ?1 AND parking_id = ?2")
                .setParameter(1, userId).setParameter(2, parkingId).executeUpdate() > 0;
    }

    public void markFull(long parkingId) {
        em.createNativeQuery("UPDATE favorite_parking SET was_full = TRUE WHERE parking_id = ?1 AND was_full = FALSE")
                .setParameter(1, parkingId).executeUpdate();
    }

    /** Conducteurs qui attendaient une place sur ce parking ; ils ne seront plus prévenus avant qu'il redevienne complet. */
    public List<Long> releaseFull(long parkingId) {
        List<Long> users = ids(em.createNativeQuery("SELECT user_id FROM favorite_parking WHERE parking_id = ?1 AND was_full = TRUE FOR UPDATE")
                .setParameter(1, parkingId).getResultList());
        em.createNativeQuery("UPDATE favorite_parking SET was_full = FALSE WHERE parking_id = ?1 AND was_full = TRUE")
                .setParameter(1, parkingId).executeUpdate();
        return users;
    }

    private static List<Long> ids(List<?> rows) {
        return rows.stream().map(r -> ((Number) r).longValue()).toList();
    }
}
