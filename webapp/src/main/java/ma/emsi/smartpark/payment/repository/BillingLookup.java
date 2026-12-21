package ma.emsi.smartpark.payment.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import ma.emsi.smartpark.common.api.UserRef;

/**
 * Lectures en SQL natif, en lecture seule, des tables des autres modules (réservation de M5, place et parking de
 * M2/M3, utilisateur de M1) : la facturation a besoin du prix garanti, du propriétaire et du parking d'une
 * réservation, et aucune de leurs classes n'est utilisée. Aucune écriture :
 * lockReservation et lockUser verrouillent seulement la ligne jusqu'à la fin de la transaction.
 */
@ApplicationScoped
public class BillingLookup {

    private static final String RESERVATION_SELECT = "SELECT r.id, r.user_id, z.parking_id, p.name, s.number,"
            + " r.start_time, r.end_time, r.status, r.guaranteed_price"
            + " FROM reservation r JOIN parking_spot s ON s.id = r.spot_id"
            + " JOIN parking_zone z ON z.id = s.zone_id JOIN parking p ON p.id = z.parking_id";

    @PersistenceContext(unitName = "smartparkPU")
    private EntityManager em;

    /** Réservation vue par la facturation. */
    public record ReservationInfo(long id, long userId, long parkingId, String parkingName, String spotNumber,
                                  LocalDateTime start, LocalDateTime end, String status, BigDecimal price) {
    }

    public Optional<ReservationInfo> reservation(long reservationId) {
        List<?> rows = em.createNativeQuery(RESERVATION_SELECT + " WHERE r.id = ?1")
                .setParameter(1, reservationId)
                .getResultList();
        return rows.stream().map(r -> toInfo((Object[]) r)).findFirst();
    }

    /** Pénalité de retard d'une sortie terminée (M7), 0 si aucune. */
    public BigDecimal exitPenalty(long reservationId) {
        List<?> rows = em.createNativeQuery("SELECT penalty FROM parking_session WHERE reservation_id = ?1 AND exit_time IS NOT NULL")
                .setParameter(1, reservationId)
                .getResultList();
        return rows.isEmpty() ? BigDecimal.ZERO : (BigDecimal) rows.get(0);
    }

    /** Verrou sur la réservation : un seul paiement à la fois. Renvoie son statut actuel (une annulation a pu passer avant). */
    public String lockReservation(long reservationId) {
        List<?> rows = em.createNativeQuery("SELECT status FROM reservation WHERE id = ?1 FOR UPDATE")
                .setParameter(1, reservationId)
                .getResultList();
        return rows.isEmpty() ? null : (String) rows.get(0);
    }

    /** Verrou sur le conducteur : une seule souscription à la fois. */
    public void lockUser(long userId) {
        em.createNativeQuery("SELECT id FROM user WHERE id = ?1 FOR UPDATE")
                .setParameter(1, userId)
                .getResultList();
    }

    /** Réservations du conducteur, des plus récentes aux plus anciennes. */
    public List<ReservationInfo> reservationsOfUser(long userId) {
        List<?> rows = em.createNativeQuery(RESERVATION_SELECT + " WHERE r.user_id = ?1 ORDER BY r.start_time DESC")
                .setParameter(1, userId)
                .getResultList();
        return rows.stream().map(r -> toInfo((Object[]) r)).toList();
    }

    /** Parking et conducteur de plusieurs réservations (liste d'administration). */
    public Map<Long, ReservationInfo> reservations(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        List<?> rows = em.createNativeQuery(RESERVATION_SELECT + " WHERE r.id IN (" + joinIds(ids) + ")")
                .getResultList();
        Map<Long, ReservationInfo> map = new HashMap<>();
        rows.forEach(r -> {
            ReservationInfo info = toInfo((Object[]) r);
            map.put(info.id(), info);
        });
        return map;
    }

    public Map<Long, UserRef> users(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        List<?> rows = em.createNativeQuery("SELECT id, full_name, email FROM user WHERE id IN (" + joinIds(ids) + ")")
                .getResultList();
        return rows.stream().map(r -> UserRef.fromRow((Object[]) r))
                .collect(Collectors.toMap(UserRef::getId, Function.identity()));
    }

    private static String joinIds(Collection<Long> ids) {
        return ids.stream().distinct().map(String::valueOf).collect(Collectors.joining(","));
    }

    private static ReservationInfo toInfo(Object[] r) {
        return new ReservationInfo(((Number) r[0]).longValue(), ((Number) r[1]).longValue(), ((Number) r[2]).longValue(),
                (String) r[3], String.valueOf(r[4]), toDateTime(r[5]), toDateTime(r[6]), String.valueOf(r[7]),
                r[8] instanceof BigDecimal b ? b : new BigDecimal(String.valueOf(r[8])));
    }

    private static LocalDateTime toDateTime(Object value) {
        if (value instanceof Timestamp t) {
            return t.toLocalDateTime();
        }
        return (LocalDateTime) value;
    }
}
