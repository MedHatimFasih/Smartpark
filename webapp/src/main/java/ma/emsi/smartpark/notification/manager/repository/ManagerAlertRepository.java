package ma.emsi.smartpark.notification.manager.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import ma.emsi.smartpark.common.enums.NotificationType;
import ma.emsi.smartpark.common.persistence.EntityManagers;
import ma.emsi.smartpark.notification.manager.model.ManagerAlert;

/** Accès aux alertes des gestionnaires (lignes de notification avec un parking). */
@ApplicationScoped
public class ManagerAlertRepository {

    /** Nombre maximal d'alertes chargées dans le fil. */
    public static final int MAX_FEED = 300;

    @PersistenceContext(unitName = "smartparkPU")
    private EntityManager em;

    public ManagerAlert save(ManagerAlert alert) {
        em.persist(alert);
        EntityManagers.flush(em);
        return alert;
    }

    public void flush() {
        EntityManagers.flush(em);
    }

    public Optional<ManagerAlert> findById(long id) {
        return Optional.ofNullable(em.find(ManagerAlert.class, id));
    }

    /** Une alerte de ce type a-t-elle été créée pour ce parking depuis « since » (anti-rafale, ix_notification_alert) ? */
    public boolean existsSince(long parkingId, NotificationType type, LocalDateTime since) {
        return !em.createQuery("SELECT a.id FROM ManagerAlert a WHERE a.parkingId = :p AND a.type = :t"
                        + " AND a.createdAt >= :since", Long.class)
                .setParameter("p", parkingId)
                .setParameter("t", type)
                .setParameter("since", since)
                .setMaxResults(1)
                .getResultList().isEmpty();
    }

    /** Fil d'alertes d'un utilisateur (seulement les lignes liées à un parking : alertes gestionnaire). */
    public List<ManagerAlert> findForUser(long userId) {
        return em.createQuery("SELECT a FROM ManagerAlert a WHERE a.userId = :u AND a.parkingId IS NOT NULL"
                        + " ORDER BY a.createdAt DESC, a.id DESC", ManagerAlert.class)
                .setParameter("u", userId)
                .setMaxResults(MAX_FEED)
                .getResultList();
    }

    public int markAllRead(long userId) {
        return em.createQuery("UPDATE ManagerAlert a SET a.read = TRUE WHERE a.userId = :u AND a.parkingId IS NOT NULL"
                        + " AND a.read = FALSE")
                .setParameter("u", userId)
                .executeUpdate();
    }

    /** Administrateurs actifs (destinataires de secours d'un parking sans gestionnaire). Lecture de la table de M1. */
    public List<Long> activeAdminIds() {
        List<?> rows = em.createNativeQuery("SELECT u.id FROM user u JOIN role r ON r.id = u.role_id"
                + " WHERE r.name = 'ADMIN' AND u.enabled = TRUE").getResultList();
        return rows.stream().map(v -> ((Number) v).longValue()).toList();
    }
}
