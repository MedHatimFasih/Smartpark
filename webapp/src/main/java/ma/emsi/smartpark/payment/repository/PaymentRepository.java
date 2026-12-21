package ma.emsi.smartpark.payment.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import ma.emsi.smartpark.common.persistence.EntityManagers;
import ma.emsi.smartpark.payment.model.Payment;
import ma.emsi.smartpark.payment.model.PaymentPurpose;
import ma.emsi.smartpark.payment.model.PaymentType;

/** Accès aux lignes de paiement. */
@ApplicationScoped
public class PaymentRepository {

    /** Garde-fou de la liste d'administration (filtrée ensuite par période et par parking). */
    public static final int MAX_ROWS = 2000;

    @PersistenceContext(unitName = "smartparkPU")
    private EntityManager em;

    public Payment save(Payment payment) {
        em.persist(payment);
        EntityManagers.flush(em);
        return payment;
    }

    /** Journal d'audit (écriture seule) ; userId null : action du système. Jamais le numéro de carte. */
    public void audit(Long userId, String action, boolean success, String details) {
        em.createNativeQuery("INSERT INTO audit_log (user_id, action, result, details, created_at) VALUES (?1, ?2, ?3, ?4, UTC_TIMESTAMP())")
                .setParameter(1, userId).setParameter(2, action).setParameter(3, success ? "SUCCESS" : "FAILURE")
                .setParameter(4, details.length() > 500 ? details.substring(0, 500) : details).executeUpdate();
    }

    public void flush() {
        EntityManagers.flush(em);
    }

    public Optional<Payment> findById(long id) {
        return Optional.ofNullable(em.find(Payment.class, id));
    }

    public Optional<Payment> findByIdForUpdate(long id) {
        return Optional.ofNullable(em.find(Payment.class, id, LockModeType.PESSIMISTIC_WRITE));
    }

    /** Débits d'une réservation pour un motif, du plus ancien au plus récent (tentatives). */
    public List<Payment> findCharges(long reservationId, PaymentPurpose purpose) {
        return em.createQuery("SELECT p FROM Payment p WHERE p.reservationId = :r AND p.purpose = :purpose"
                        + " AND p.type = :charge ORDER BY p.attempt, p.id", Payment.class)
                .setParameter("r", reservationId)
                .setParameter("purpose", purpose)
                .setParameter("charge", PaymentType.CHARGE)
                .getResultList();
    }

    /**
     * Même liste, en lecture verrouillante : voit les paiements validés entre-temps par une autre transaction
     * (une lecture simple garderait l'instantané REPEATABLE READ du début). Appeler BillingLookup.lockReservation avant.
     */
    public List<Payment> findChargesForUpdate(long reservationId, PaymentPurpose purpose) {
        return em.createQuery("SELECT p FROM Payment p WHERE p.reservationId = :r AND p.purpose = :purpose"
                        + " AND p.type = :charge ORDER BY p.attempt, p.id", Payment.class)
                .setParameter("r", reservationId)
                .setParameter("purpose", purpose)
                .setParameter("charge", PaymentType.CHARGE)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .getResultList();
    }

    /** Total déjà remboursé sur un débit verrouillé (lecture verrouillante, pour la même raison). */
    public BigDecimal refundedTotal(long chargeId) {
        return em.createQuery("SELECT p FROM Payment p WHERE p.parentPaymentId = :id", Payment.class)
                .setParameter("id", chargeId)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .getResultList().stream()
                .map(Payment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Lignes d'un conducteur : celles de ses réservations et de ses abonnements. */
    public List<Payment> findForTargets(Collection<Long> reservationIds, Collection<Long> subscriptionIds) {
        if (reservationIds.isEmpty() && subscriptionIds.isEmpty()) {
            return List.of();
        }
        List<String> where = new ArrayList<>();
        if (!reservationIds.isEmpty()) {
            where.add("p.reservationId IN :r");
        }
        if (!subscriptionIds.isEmpty()) {
            where.add("p.subscriptionId IN :s");
        }
        var query = em.createQuery("SELECT p FROM Payment p WHERE " + String.join(" OR ", where)
                + " ORDER BY p.createdAt DESC, p.id DESC", Payment.class);
        if (!reservationIds.isEmpty()) {
            query.setParameter("r", reservationIds);
        }
        if (!subscriptionIds.isEmpty()) {
            query.setParameter("s", subscriptionIds);
        }
        return query.getResultList();
    }

    /** Lignes créées dans la période [from, to[ (bornes facultatives), les plus récentes d'abord. */
    public List<Payment> findBetween(LocalDateTime from, LocalDateTime to) {
        StringBuilder jpql = new StringBuilder("SELECT p FROM Payment p WHERE 1 = 1");
        if (from != null) {
            jpql.append(" AND p.createdAt >= :from");
        }
        if (to != null) {
            jpql.append(" AND p.createdAt < :to");
        }
        var query = em.createQuery(jpql.append(" ORDER BY p.createdAt DESC, p.id DESC").toString(), Payment.class)
                .setMaxResults(MAX_ROWS);
        if (from != null) {
            query.setParameter("from", from);
        }
        if (to != null) {
            query.setParameter("to", to);
        }
        return query.getResultList();
    }
}
