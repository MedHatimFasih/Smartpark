package ma.emsi.smartpark.spot.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.List;
import ma.emsi.smartpark.spot.model.SpotStatusHistory;

/** Historique des états : ajout et lecture seulement (la base refuse UPDATE et DELETE). */
@ApplicationScoped
public class SpotStatusHistoryRepository {

    @PersistenceContext(unitName = "smartparkPU")
    private EntityManager em;

    public void add(SpotStatusHistory line) {
        em.persist(line);
    }

    public List<SpotStatusHistory> findBySpot(long spotId, int max) {
        return em.createQuery("SELECT h FROM SpotStatusHistory h WHERE h.spot.id = :spot ORDER BY h.changedAt DESC, h.id DESC",
                        SpotStatusHistory.class)
                .setParameter("spot", spotId)
                .setMaxResults(max)
                .getResultList();
    }
}
