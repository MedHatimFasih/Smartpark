package ma.emsi.smartpark.parking.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import ma.emsi.smartpark.common.persistence.EntityManagers;
import ma.emsi.smartpark.contract.dto.OccupancySnapshot;
import ma.emsi.smartpark.parking.model.Parking;

/** Accès aux parkings et à la vue de capacité v_parking_capacity. */
@ApplicationScoped
public class ParkingRepository {

    @PersistenceContext(unitName = "smartparkPU")
    private EntityManager em;

    public Parking save(Parking parking) {
        em.persist(parking);
        EntityManagers.flush(em);
        return parking;
    }

    public void flush() {
        EntityManagers.flush(em);
    }

    /** Parking non supprimé. */
    public Optional<Parking> findById(long id) {
        Parking parking = em.find(Parking.class, id);
        return parking == null || parking.isDeleted() ? Optional.empty() : Optional.of(parking);
    }

    /** Même chose avec un verrou d'écriture, pour les changements à plusieurs tables. */
    public Optional<Parking> findByIdForUpdate(long id) {
        Parking parking = em.find(Parking.class, id, LockModeType.PESSIMISTIC_WRITE);
        return parking == null || parking.isDeleted() ? Optional.empty() : Optional.of(parking);
    }

    /** Liste filtrée : active (null = tous les statuts), ids pour le périmètre d'un gestionnaire (null = tous). */
    public List<Parking> search(String text, Boolean active, Collection<Long> ids, int page, int size) {
        if (ids != null && ids.isEmpty()) {
            return List.of();
        }
        return filtered("SELECT p FROM Parking p", " ORDER BY p.name", Parking.class, text, active, ids)
                .setFirstResult(page * size)
                .setMaxResults(size)
                .getResultList();
    }

    public long count(String text, Boolean active, Collection<Long> ids) {
        if (ids != null && ids.isEmpty()) {
            return 0;
        }
        return filtered("SELECT COUNT(p) FROM Parking p", "", Long.class, text, active, ids).getSingleResult();
    }

    private <T> TypedQuery<T> filtered(String select, String orderBy, Class<T> type, String text, Boolean active,
                                       Collection<Long> ids) {
        StringBuilder jpql = new StringBuilder(select).append(" WHERE p.deletedAt IS NULL");
        if (active != null) {
            jpql.append(" AND p.active = :active");
        }
        if (ids != null) {
            jpql.append(" AND p.id IN :ids");
        }
        if (like(text) != null) {
            jpql.append(" AND (LOWER(p.name) LIKE :text OR LOWER(p.address) LIKE :text)");
        }
        TypedQuery<T> query = em.createQuery(jpql.append(orderBy).toString(), type);
        if (active != null) {
            query.setParameter("active", active);
        }
        if (ids != null) {
            query.setParameter("ids", ids);
        }
        if (like(text) != null) {
            query.setParameter("text", like(text));
        }
        return query;
    }

    /** Parkings actifs dans un carré autour du point (premier filtre, la distance exacte est calculée ensuite). */
    public List<Parking> findActiveInBox(BigDecimal minLat, BigDecimal maxLat, BigDecimal minLon, BigDecimal maxLon) {
        return em.createQuery("SELECT p FROM Parking p WHERE p.deletedAt IS NULL AND p.active = TRUE"
                        + " AND p.latitude BETWEEN :minLat AND :maxLat AND p.longitude BETWEEN :minLon AND :maxLon", Parking.class)
                .setParameter("minLat", minLat)
                .setParameter("maxLat", maxLat)
                .setParameter("minLon", minLon)
                .setParameter("maxLon", maxLon)
                .getResultList();
    }

    public List<Long> findActiveIds() {
        return em.createQuery("SELECT p.id FROM Parking p WHERE p.deletedAt IS NULL AND p.active = TRUE ORDER BY p.id", Long.class)
                .getResultList();
    }

    /** Lecture de la vue v_parking_capacity (MySQL renvoie des DECIMAL pour les SUM : conversion par Number). */
    public Optional<OccupancySnapshot> occupancy(long parkingId) {
        List<?> rows = em.createNativeQuery("SELECT parking_id, capacity, free_spots, reserved_spots, occupied_spots,"
                        + " unavailable_spots FROM v_parking_capacity WHERE parking_id = ?1")
                .setParameter(1, parkingId)
                .getResultList();
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        Object[] row = (Object[]) rows.get(0);
        return Optional.of(new OccupancySnapshot(
                ((Number) row[0]).longValue(), intOf(row[1]), intOf(row[2]), intOf(row[3]), intOf(row[4]), intOf(row[5])));
    }

    private static int intOf(Object value) {
        return value == null ? 0 : ((Number) value).intValue();
    }

    private static String like(String text) {
        return text == null || text.isBlank() ? null : "%" + text.trim().toLowerCase() + "%";
    }
}
