package ma.emsi.smartpark.iot.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import ma.emsi.smartpark.common.persistence.EntityManagers;
import ma.emsi.smartpark.iot.model.Sensor;
import ma.emsi.smartpark.iot.model.SensorStatus;

/** Accès aux capteurs. */
@ApplicationScoped
public class SensorRepository {

    @PersistenceContext(unitName = "smartparkPU")
    private EntityManager em;

    public Sensor save(Sensor sensor) {
        em.persist(sensor);
        EntityManagers.flush(em);
        return sensor;
    }

    public void flush() {
        EntityManagers.flush(em);
    }

    public Optional<Sensor> findById(long id) {
        return Optional.ofNullable(em.find(Sensor.class, id));
    }

    public Optional<Sensor> findByIdForUpdate(long id) {
        return Optional.ofNullable(em.find(Sensor.class, id, LockModeType.PESSIMISTIC_WRITE));
    }

    public Optional<Sensor> findByCode(String code) {
        return em.createQuery("SELECT s FROM Sensor s WHERE s.code = :code", Sensor.class)
                .setParameter("code", code)
                .getResultList().stream().findFirst();
    }

    public Optional<Sensor> findBySpot(long spotId) {
        return em.createQuery("SELECT s FROM Sensor s WHERE s.spotId = :spot", Sensor.class)
                .setParameter("spot", spotId)
                .getResultList().stream().findFirst();
    }

    public List<Sensor> findBySpots(Collection<Long> spotIds) {
        if (spotIds.isEmpty()) {
            return List.of();
        }
        return em.createQuery("SELECT s FROM Sensor s WHERE s.spotId IN :spots ORDER BY s.code", Sensor.class)
                .setParameter("spots", spotIds)
                .getResultList();
    }

    public List<Sensor> findUnassigned() {
        return em.createQuery("SELECT s FROM Sensor s WHERE s.spotId IS NULL ORDER BY s.code", Sensor.class)
                .getResultList();
    }

    /** Capteurs en ligne sans message depuis la limite : à passer hors ligne. */
    public List<Sensor> findSilentSince(LocalDateTime limit) {
        return em.createQuery("SELECT s FROM Sensor s WHERE s.status = :online"
                        + " AND (s.lastSeenAt IS NULL OR s.lastSeenAt < :limit)", Sensor.class)
                .setParameter("online", SensorStatus.ONLINE)
                .setParameter("limit", limit)
                .getResultList();
    }
}
