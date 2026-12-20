package ma.emsi.smartpark.parking.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.List;
import java.util.Optional;
import ma.emsi.smartpark.common.persistence.EntityManagers;
import ma.emsi.smartpark.parking.model.ParkingZone;

/** Accès aux zones. */
@ApplicationScoped
public class ParkingZoneRepository {

    @PersistenceContext(unitName = "smartparkPU")
    private EntityManager em;

    public ParkingZone save(ParkingZone zone) {
        em.persist(zone);
        EntityManagers.flush(em);
        return zone;
    }

    public void flush() {
        EntityManagers.flush(em);
    }

    /** Zone, même supprimée (pour retrouver son parking). */
    public Optional<ParkingZone> findAnyById(long id) {
        return Optional.ofNullable(em.find(ParkingZone.class, id));
    }

    /** Zone non supprimée. */
    public Optional<ParkingZone> findById(long id) {
        return findAnyById(id).filter(z -> z.getDeletedAt() == null);
    }

    public List<ParkingZone> findActiveByParking(long parkingId) {
        return em.createQuery("SELECT z FROM ParkingZone z WHERE z.parking.id = :parkingId AND z.active = TRUE"
                        + " AND z.deletedAt IS NULL ORDER BY z.floor, z.code", ParkingZone.class)
                .setParameter("parkingId", parkingId)
                .getResultList();
    }

    /** Code déjà utilisé dans ce parking (y compris par une zone supprimée : contrainte unique en base). */
    public boolean codeExists(long parkingId, String code, Long exceptZoneId) {
        return em.createQuery("SELECT COUNT(z) FROM ParkingZone z WHERE z.parking.id = :parkingId"
                        + " AND LOWER(z.code) = :code AND z.id <> :except", Long.class)
                .setParameter("parkingId", parkingId)
                .setParameter("code", code.trim().toLowerCase())
                .setParameter("except", exceptZoneId == null ? -1L : exceptZoneId)
                .getSingleResult() > 0;
    }
}
