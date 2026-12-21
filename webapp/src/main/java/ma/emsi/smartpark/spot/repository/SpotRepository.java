package ma.emsi.smartpark.spot.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.enums.SpotStatus;
import ma.emsi.smartpark.common.persistence.EntityManagers;
import ma.emsi.smartpark.spot.model.Spot;

/** Accès aux places. */
@ApplicationScoped
public class SpotRepository {

    @PersistenceContext(unitName = "smartparkPU")
    private EntityManager em;

    public Spot save(Spot spot) {
        em.persist(spot);
        EntityManagers.flush(em);
        return spot;
    }

    public void flush() {
        EntityManagers.flush(em);
    }

    /** Place, même désactivée. */
    public Optional<Spot> findById(long id) {
        return Optional.ofNullable(em.find(Spot.class, id));
    }

    /** Verrou d'écriture pour un changement d'état : deux changements simultanés passent l'un après l'autre. */
    public Optional<Spot> findByIdForUpdate(long id) {
        return Optional.ofNullable(em.find(Spot.class, id, LockModeType.PESSIMISTIC_WRITE));
    }

    public List<Spot> findActiveByZones(Collection<Long> zoneIds, SpotCategory category, SpotStatus status) {
        if (zoneIds.isEmpty()) {
            return List.of();
        }
        StringBuilder jpql = new StringBuilder("SELECT s FROM Spot s WHERE s.zoneId IN :zones AND s.active = TRUE"
                + " AND s.deletedAt IS NULL");
        if (category != null) {
            jpql.append(" AND s.category = :category");
        }
        if (status != null) {
            jpql.append(" AND s.status = :status");
        }
        var query = em.createQuery(jpql.append(" ORDER BY s.zoneId, s.number").toString(), Spot.class)
                .setParameter("zones", zoneIds);
        if (category != null) {
            query.setParameter("category", category);
        }
        if (status != null) {
            query.setParameter("status", status);
        }
        return query.getResultList();
    }

    public long countActiveByZones(Collection<Long> zoneIds, SpotCategory category, SpotStatus status) {
        if (zoneIds.isEmpty()) {
            return 0;
        }
        StringBuilder jpql = new StringBuilder("SELECT COUNT(s) FROM Spot s WHERE s.zoneId IN :zones AND s.active = TRUE"
                + " AND s.deletedAt IS NULL");
        if (category != null) {
            jpql.append(" AND s.category = :category");
        }
        if (status != null) {
            jpql.append(" AND s.status = :status");
        }
        var query = em.createQuery(jpql.toString(), Long.class).setParameter("zones", zoneIds);
        if (category != null) {
            query.setParameter("category", category);
        }
        if (status != null) {
            query.setParameter("status", status);
        }
        return query.getSingleResult();
    }

    /** Numéro déjà pris dans la zone (y compris par une place désactivée : contrainte unique en base). */
    public boolean numberExists(long zoneId, String number, Long exceptSpotId) {
        return em.createQuery("SELECT COUNT(s) FROM Spot s WHERE s.zoneId = :zone AND LOWER(s.number) = :number"
                        + " AND s.id <> :except", Long.class)
                .setParameter("zone", zoneId)
                .setParameter("number", number.trim().toLowerCase())
                .setParameter("except", exceptSpotId == null ? -1L : exceptSpotId)
                .getSingleResult() > 0;
    }

    public List<String> numbersOfZone(long zoneId) {
        return em.createQuery("SELECT LOWER(s.number) FROM Spot s WHERE s.zoneId = :zone", String.class)
                .setParameter("zone", zoneId)
                .getResultList();
    }
}
