package ma.emsi.smartpark.notification.driver.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import ma.emsi.smartpark.common.enums.NotificationType;
import ma.emsi.smartpark.notification.driver.model.Notification;

/** Notifications, types coupés par l'utilisateur et rappels déjà envoyés. */
@ApplicationScoped
public class NotificationRepository {

    @PersistenceContext(unitName = "smartparkPU")
    private EntityManager em;

    public void add(Notification notification) {
        em.persist(notification);
    }

    public Optional<Notification> findById(long id) {
        return Optional.ofNullable(em.find(Notification.class, id));
    }

    public List<Notification> findLatest(long userId, int max) {
        return em.createQuery("SELECT n FROM Notification n WHERE n.userId = :userId ORDER BY n.id DESC", Notification.class)
                .setParameter("userId", userId)
                .setMaxResults(max)
                .getResultList();
    }

    public long countUnread(long userId) {
        return em.createQuery("SELECT COUNT(n) FROM Notification n WHERE n.userId = :userId AND n.read = FALSE", Long.class)
                .setParameter("userId", userId)
                .getSingleResult();
    }

    public void markAllRead(long userId) {
        em.createQuery("UPDATE Notification n SET n.read = TRUE WHERE n.userId = :userId AND n.read = FALSE")
                .setParameter("userId", userId)
                .executeUpdate();
    }

    public boolean isMuted(long userId, NotificationType type) {
        return ((Number) em.createNativeQuery("SELECT COUNT(*) FROM notification_mute WHERE user_id = ?1 AND type = ?2")
                .setParameter(1, userId).setParameter(2, type.name()).getSingleResult()).longValue() > 0;
    }

    public Set<NotificationType> mutedTypes(long userId) {
        List<?> types = em.createNativeQuery("SELECT type FROM notification_mute WHERE user_id = ?1")
                .setParameter(1, userId).getResultList();
        return types.stream().map(t -> NotificationType.valueOf((String) t)).collect(Collectors.toSet());
    }

    /** IGNORE : deux clics simultanés ne donnent pas d'erreur. */
    public void mute(long userId, NotificationType type) {
        em.createNativeQuery("INSERT IGNORE INTO notification_mute (user_id, type) VALUES (?1, ?2)")
                .setParameter(1, userId).setParameter(2, type.name()).executeUpdate();
    }

    public void unmute(long userId, NotificationType type) {
        em.createNativeQuery("DELETE FROM notification_mute WHERE user_id = ?1 AND type = ?2")
                .setParameter(1, userId).setParameter(2, type.name()).executeUpdate();
    }

    /** Vrai seulement la première fois pour une réservation : la clé primaire empêche le double envoi. */
    public boolean markReminded(long reservationId, LocalDateTime when) {
        return em.createNativeQuery("INSERT IGNORE INTO reservation_reminder (reservation_id, sent_at) VALUES (?1, ?2)")
                .setParameter(1, reservationId).setParameter(2, when).executeUpdate() == 1;
    }
}
