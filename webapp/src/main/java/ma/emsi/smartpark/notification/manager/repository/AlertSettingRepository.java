package ma.emsi.smartpark.notification.manager.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.Optional;
import ma.emsi.smartpark.common.persistence.EntityManagers;
import ma.emsi.smartpark.notification.manager.model.AlertSetting;

/** Accès aux réglages d'alerte (un par parking au plus, plus le réglage global). */
@ApplicationScoped
public class AlertSettingRepository {

    @PersistenceContext(unitName = "smartparkPU")
    private EntityManager em;

    public AlertSetting save(AlertSetting setting) {
        em.persist(setting);
        EntityManagers.flush(em);
        return setting;
    }

    public void flush() {
        EntityManagers.flush(em);
    }

    /** Réglage propre du parking, ou réglage global si parkingId est null. */
    public Optional<AlertSetting> findExact(Long parkingId) {
        String jpql = parkingId == null
                ? "SELECT s FROM AlertSetting s WHERE s.parkingId IS NULL"
                : "SELECT s FROM AlertSetting s WHERE s.parkingId = :p";
        var query = em.createQuery(jpql, AlertSetting.class);
        if (parkingId != null) {
            query.setParameter("p", parkingId);
        }
        return query.setMaxResults(1).getResultList().stream().findFirst();
    }

    /** Réglage applicable : celui du parking, sinon le global, sinon les valeurs par défaut. */
    public AlertSetting effective(long parkingId) {
        return findExact(parkingId).or(() -> findExact(null)).orElseGet(AlertSetting::new);
    }
}
