package ma.emsi.smartpark.iot.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.List;
import java.util.Optional;
import ma.emsi.smartpark.iot.model.SensorAssignment;

/** Historique des associations capteur ↔ place. */
@ApplicationScoped
public class SensorAssignmentRepository {

    @PersistenceContext(unitName = "smartparkPU")
    private EntityManager em;

    public void add(SensorAssignment assignment) {
        em.persist(assignment);
    }

    public Optional<SensorAssignment> findCurrent(long sensorId) {
        return em.createQuery("SELECT a FROM SensorAssignment a WHERE a.sensor.id = :sensor AND a.unassignedAt IS NULL"
                        + " ORDER BY a.assignedAt DESC", SensorAssignment.class)
                .setParameter("sensor", sensorId)
                .setMaxResults(1)
                .getResultList().stream().findFirst();
    }

    public List<SensorAssignment> findBySensor(long sensorId) {
        return em.createQuery("SELECT a FROM SensorAssignment a WHERE a.sensor.id = :sensor"
                        + " ORDER BY a.assignedAt DESC, a.id DESC", SensorAssignment.class)
                .setParameter("sensor", sensorId)
                .getResultList();
    }
}
