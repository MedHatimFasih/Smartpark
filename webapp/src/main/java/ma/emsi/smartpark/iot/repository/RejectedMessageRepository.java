package ma.emsi.smartpark.iot.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.LocalDateTime;
import java.util.List;
import ma.emsi.smartpark.iot.model.SensorRejectedMessage;

/** Journal des messages MQTT rejetés. */
@ApplicationScoped
public class RejectedMessageRepository {

    @PersistenceContext(unitName = "smartparkPU")
    private EntityManager em;

    public void add(SensorRejectedMessage message) {
        em.persist(message);
    }

    /** sensorId null = tous les messages rejetés (y compris de capteurs inconnus). */
    public List<SensorRejectedMessage> findLatest(Long sensorId, int max) {
        String where = sensorId == null ? "" : " WHERE r.sensor.id = :sensor";
        var query = em.createQuery("SELECT r FROM SensorRejectedMessage r" + where
                + " ORDER BY r.receivedAt DESC, r.id DESC", SensorRejectedMessage.class);
        if (sensorId != null) {
            query.setParameter("sensor", sensorId);
        }
        return query.setMaxResults(max).getResultList();
    }

    public int deleteBefore(LocalDateTime limit) {
        return em.createQuery("DELETE FROM SensorRejectedMessage r WHERE r.receivedAt < :limit")
                .setParameter("limit", limit)
                .executeUpdate();
    }
}
