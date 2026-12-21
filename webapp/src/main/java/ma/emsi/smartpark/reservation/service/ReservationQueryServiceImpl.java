package ma.emsi.smartpark.reservation.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import ma.emsi.smartpark.common.enums.ReservationStatus;
import ma.emsi.smartpark.contract.ReservationQueryService;
import ma.emsi.smartpark.contract.dto.ReservationSummary;
import ma.emsi.smartpark.reservation.repository.ReservationRepository;

/** Lecture des réservations pour les autres modules. */
@ApplicationScoped
public class ReservationQueryServiceImpl implements ReservationQueryService {

    // shortcut: SQL natif tant que l'entité Reservation n'existe pas ; passer par l'entité quand M5 sera développé
    private static final String COLUMNS = "SELECT id, user_id, spot_id, start_time, end_time, status FROM reservation ";
    private static final String ACTIVE = "status IN ('CONFIRMEE', 'EN_COURS')";

    @PersistenceContext(unitName = "smartparkPU")
    private EntityManager em;

    @Inject
    private ReservationRepository reservations;

    @Override
    public Optional<ReservationSummary> findById(long reservationId) {
        return list(em.createNativeQuery(COLUMNS + "WHERE id = ?1").setParameter(1, reservationId).getResultList())
                .stream().findFirst();
    }

    @Override
    public Optional<ReservationSummary> findActiveBySpot(long spotId) {
        return list(em.createNativeQuery(COLUMNS + "WHERE spot_id = ?1 AND " + ACTIVE + " ORDER BY start_time")
                .setParameter(1, spotId).setMaxResults(1).getResultList())
                .stream().findFirst();
    }

    @Override
    public Set<Long> findBusySpots(Collection<Long> spotIds, LocalDateTime start, LocalDateTime end) {
        return reservations.busySpots(spotIds, start, end);
    }

    @Override
    public List<ReservationSummary> findEndingBetween(LocalDateTime from, LocalDateTime to) {
        return list(em.createNativeQuery(COLUMNS + "WHERE " + ACTIVE + " AND end_time > ?1 AND end_time <= ?2")
                .setParameter(1, from).setParameter(2, to).getResultList());
    }

    private static List<ReservationSummary> list(List<?> rows) {
        return rows.stream().map(row -> {
            Object[] c = (Object[]) row;
            return new ReservationSummary(((Number) c[0]).longValue(), ((Number) c[1]).longValue(), ((Number) c[2]).longValue(),
                    time(c[3]), time(c[4]), ReservationStatus.valueOf((String) c[5]));
        }).toList();
    }

    private static LocalDateTime time(Object value) {
        return value instanceof Timestamp t ? t.toLocalDateTime() : (LocalDateTime) value;
    }
}
