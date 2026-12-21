package ma.emsi.smartpark.iot.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.LocalDateTime;
import java.util.List;
import ma.emsi.smartpark.iot.model.SensorMeasurement;

/** Accès aux mesures des capteurs. */
@ApplicationScoped
public class SensorMeasurementRepository {

    @PersistenceContext(unitName = "smartparkPU")
    private EntityManager em;

    public void add(SensorMeasurement measurement) {
        em.persist(measurement);
    }

    public List<SensorMeasurement> findLatest(long sensorId, int max) {
        return em.createQuery("SELECT m FROM SensorMeasurement m WHERE m.sensor.id = :sensor"
                        + " ORDER BY m.measuredAt DESC, m.id DESC", SensorMeasurement.class)
                .setParameter("sensor", sensorId)
                .setMaxResults(max)
                .getResultList();
    }

    /** Vrai si cette mesure exacte (capteur, horodatage à la seconde, valeur) est déjà enregistrée : message en double. */
    public boolean exists(long sensorId, LocalDateTime measuredAt, boolean occupied) {
        return !em.createQuery("SELECT m.id FROM SensorMeasurement m WHERE m.sensor.id = :sensor"
                        + " AND m.measuredAt = :at AND m.occupied = :occupied", Long.class)
                .setParameter("sensor", sensorId)
                .setParameter("at", measuredAt)
                .setParameter("occupied", occupied)
                .setMaxResults(1)
                .getResultList().isEmpty();
    }

    /** Valeurs « occupé » reçues depuis une date, dans l'ordre chronologique (détection des rebonds). */
    public List<Boolean> occupiedSince(long sensorId, LocalDateTime since) {
        return em.createQuery("SELECT m.occupied FROM SensorMeasurement m WHERE m.sensor.id = :sensor"
                        + " AND m.measuredAt >= :since ORDER BY m.measuredAt, m.id", Boolean.class)
                .setParameter("sensor", sensorId)
                .setParameter("since", since)
                .getResultList();
    }

    /** Purge des mesures plus anciennes que la limite (index ix_measure_purge). */
    public int deleteBefore(LocalDateTime limit) {
        return em.createQuery("DELETE FROM SensorMeasurement m WHERE m.measuredAt < :limit")
                .setParameter("limit", limit)
                .executeUpdate();
    }
}
