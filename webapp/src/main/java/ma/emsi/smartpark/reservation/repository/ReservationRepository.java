package ma.emsi.smartpark.reservation.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import ma.emsi.smartpark.common.enums.ReservationStatus;
import ma.emsi.smartpark.reservation.model.Reservation;
import ma.emsi.smartpark.reservation.model.ReservationHistory;

/** Réservations, historique et clés d'idempotence. */
@ApplicationScoped
public class ReservationRepository {

    /** Statuts qui occupent une place sur leur créneau. */
    private static final String ACTIVE = "('CONFIRMEE', 'EN_COURS')";

    @PersistenceContext(unitName = "smartparkPU")
    private EntityManager em;

    public void add(Reservation reservation) {
        em.persist(reservation);
        em.flush();
    }

    public void addHistory(ReservationHistory history) {
        em.persist(history);
    }

    public Optional<Reservation> findById(long id) {
        return Optional.ofNullable(em.find(Reservation.class, id));
    }

    /** Verrouille la ligne : annulation, expiration et entrée ne se croisent pas. */
    public Optional<Reservation> findByIdForUpdate(long id) {
        return Optional.ofNullable(em.find(Reservation.class, id, LockModeType.PESSIMISTIC_WRITE));
    }

    public List<Reservation> findByUser(long userId, int max) {
        return em.createQuery("SELECT r FROM Reservation r WHERE r.userId = :userId ORDER BY r.startTime DESC, r.id DESC", Reservation.class)
                .setParameter("userId", userId).setMaxResults(max).getResultList();
    }

    public List<Reservation> findLatest(int max) {
        return em.createQuery("SELECT r FROM Reservation r ORDER BY r.startTime DESC, r.id DESC", Reservation.class)
                .setMaxResults(max).getResultList();
    }

    public List<Reservation> findBySpots(Collection<Long> spotIds, int max) {
        if (spotIds.isEmpty()) {
            return List.of();
        }
        return em.createQuery("SELECT r FROM Reservation r WHERE r.spotId IN :spots ORDER BY r.startTime DESC, r.id DESC", Reservation.class)
                .setParameter("spots", spotIds).setMaxResults(max).getResultList();
    }

    /** Réservations confirmées, la plus proche d'abord ; spotIds null : tous les parkings. */
    public List<Reservation> findConfirmed(Collection<Long> spotIds) {
        if (spotIds != null && spotIds.isEmpty()) {
            return List.of();
        }
        var query = em.createQuery("SELECT r FROM Reservation r WHERE r.status = :status "
                + (spotIds == null ? "" : "AND r.spotId IN :spots ") + "ORDER BY r.startTime, r.id", Reservation.class)
                .setParameter("status", ReservationStatus.CONFIRMEE);
        return (spotIds == null ? query : query.setParameter("spots", spotIds)).getResultList();
    }

    public List<ReservationHistory> history(Collection<Long> reservationIds) {
        if (reservationIds.isEmpty()) {
            return List.of();
        }
        return em.createQuery("SELECT h FROM ReservationHistory h WHERE h.reservationId IN :ids ORDER BY h.id", ReservationHistory.class)
                .setParameter("ids", reservationIds).getResultList();
    }

    /** Réservations confirmées dont le début est passé avant la limite, verrouillées. */
    public List<Reservation> findToExpire(LocalDateTime startedBefore) {
        return em.createQuery("SELECT r FROM Reservation r WHERE r.status = :status AND r.startTime < :limit", Reservation.class)
                .setParameter("status", ReservationStatus.CONFIRMEE)
                .setParameter("limit", startedBefore)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .getResultList();
    }

    /**
     * Réservations actives qui chevauchent [start ; end[ sur une place : début &lt; fin existante ET fin &gt; début existant.
     * Lecture verrouillante (FOR UPDATE) : elle voit les réservations validées par les autres pendant notre transaction,
     * ce que ne fait pas une lecture simple sous MySQL (REPEATABLE READ).
     */
    public long countOverlapping(long spotId, LocalDateTime start, LocalDateTime end, long excludeId) {
        return ((Number) em.createNativeQuery("SELECT COUNT(*) FROM reservation WHERE spot_id = ?1 AND id <> ?2 AND status IN "
                        + ACTIVE + " AND start_time < ?3 AND end_time > ?4 FOR UPDATE")
                .setParameter(1, spotId).setParameter(2, excludeId).setParameter(3, end).setParameter(4, start)
                .getSingleResult()).longValue();
    }

    /** Même contrôle pour un véhicule : il ne peut pas être sur deux places à la fois. */
    public long countVehicleOverlapping(long vehicleId, LocalDateTime start, LocalDateTime end, long excludeId) {
        return ((Number) em.createNativeQuery("SELECT COUNT(*) FROM reservation WHERE vehicle_id = ?1 AND id <> ?2 AND status IN "
                        + ACTIVE + " AND start_time < ?3 AND end_time > ?4 FOR UPDATE")
                .setParameter(1, vehicleId).setParameter(2, excludeId).setParameter(3, end).setParameter(4, start)
                .getSingleResult()).longValue();
    }

    /** Places déjà prises sur le créneau, parmi celles données (lecture simple : sert seulement au classement). */
    public Set<Long> busySpots(Collection<Long> spotIds, LocalDateTime start, LocalDateTime end) {
        if (spotIds.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(em.createQuery("SELECT r.spotId FROM Reservation r WHERE r.spotId IN :spots AND r.status IN :active "
                        + "AND r.startTime < :end AND r.endTime > :start", Long.class)
                .setParameter("spots", spotIds)
                .setParameter("active", List.of(ReservationStatus.CONFIRMEE, ReservationStatus.EN_COURS))
                .setParameter("end", end).setParameter("start", start)
                .getResultList());
    }

    /** Prend la clé pour cette opération. Faux si elle existe déjà (même une demande encore en cours : on attend sa fin). */
    public boolean claimKey(long userId, String operation, String key, LocalDateTime now) {
        return em.createNativeQuery("INSERT IGNORE INTO idempotency_key (user_id, key_value, operation, created_at) VALUES (?1, ?2, ?3, ?4)")
                .setParameter(1, userId).setParameter(2, key).setParameter(3, operation).setParameter(4, now)
                .executeUpdate() == 1;
    }

    public Optional<Long> keyResource(long userId, String operation, String key) {
        List<?> rows = em.createNativeQuery("SELECT resource_id FROM idempotency_key WHERE user_id = ?1 AND operation = ?2 AND key_value = ?3 FOR UPDATE")
                .setParameter(1, userId).setParameter(2, operation).setParameter(3, key).getResultList();
        return rows.stream().filter(r -> r != null).map(r -> ((Number) r).longValue()).findFirst();
    }

    public void setKeyResource(long userId, String operation, String key, long resourceId) {
        em.createNativeQuery("UPDATE idempotency_key SET resource_id = ?1 WHERE user_id = ?2 AND operation = ?3 AND key_value = ?4")
                .setParameter(1, resourceId).setParameter(2, userId).setParameter(3, operation).setParameter(4, key).executeUpdate();
    }
}
