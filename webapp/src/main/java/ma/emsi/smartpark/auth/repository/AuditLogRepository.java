package ma.emsi.smartpark.auth.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.List;
import ma.emsi.smartpark.auth.model.AuditLog;

/** Journal d'audit : écriture seule, lecture par l'administrateur. */
@ApplicationScoped
public class AuditLogRepository {

    @PersistenceContext(unitName = "smartparkPU")
    private EntityManager em;

    public void add(AuditLog entry) {
        em.persist(entry);
    }

    /** Lignes les plus récentes d'abord. */
    public List<AuditLog> findLatest(int max) {
        return em.createQuery("SELECT a FROM AuditLog a LEFT JOIN FETCH a.user ORDER BY a.id DESC", AuditLog.class)
                .setMaxResults(max)
                .getResultList();
    }
}
