package ma.emsi.smartpark.payment.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import ma.emsi.smartpark.common.persistence.EntityManagers;
import ma.emsi.smartpark.payment.model.Subscription;
import ma.emsi.smartpark.payment.model.SubscriptionStatus;

/** Accès aux abonnements (index ix_subscription_active). */
@ApplicationScoped
public class SubscriptionRepository {

    @PersistenceContext(unitName = "smartparkPU")
    private EntityManager em;

    public Subscription save(Subscription subscription) {
        em.persist(subscription);
        EntityManagers.flush(em);
        return subscription;
    }

    public void flush() {
        EntityManagers.flush(em);
    }

    /** Abonnement actif qui couvre ce jour. */
    public Optional<Subscription> findActive(long userId, LocalDate day) {
        return em.createQuery("SELECT s FROM Subscription s WHERE s.userId = :u AND s.status = :active"
                        + " AND s.startDate <= :day AND s.endDate >= :day ORDER BY s.endDate DESC", Subscription.class)
                .setParameter("u", userId)
                .setParameter("active", SubscriptionStatus.ACTIVE)
                .setParameter("day", day)
                .setMaxResults(1)
                .getResultList().stream().findFirst();
    }

    /** Même recherche en lecture verrouillante, à appeler après BillingLookup.lockUser (souscription). */
    public Optional<Subscription> findActiveForUpdate(long userId, LocalDate day) {
        return em.createQuery("SELECT s FROM Subscription s WHERE s.userId = :u AND s.status = :active"
                        + " AND s.startDate <= :day AND s.endDate >= :day", Subscription.class)
                .setParameter("u", userId)
                .setParameter("active", SubscriptionStatus.ACTIVE)
                .setParameter("day", day)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .getResultList().stream().findFirst();
    }

    public Optional<Subscription> findById(long id) {
        return Optional.ofNullable(em.find(Subscription.class, id));
    }

    public List<Subscription> findAllById(java.util.Collection<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return em.createQuery("SELECT s FROM Subscription s WHERE s.id IN :ids", Subscription.class)
                .setParameter("ids", ids)
                .getResultList();
    }

    public List<Long> idsOfUser(long userId) {
        return em.createQuery("SELECT s.id FROM Subscription s WHERE s.userId = :u", Long.class)
                .setParameter("u", userId)
                .getResultList();
    }

    /** Abonnements actifs dont la fin est passée. */
    public int expireEndedBefore(LocalDate day) {
        return em.createQuery("UPDATE Subscription s SET s.status = :expired WHERE s.status = :active AND s.endDate < :day")
                .setParameter("expired", SubscriptionStatus.EXPIRED)
                .setParameter("active", SubscriptionStatus.ACTIVE)
                .setParameter("day", day)
                .executeUpdate();
    }
}
