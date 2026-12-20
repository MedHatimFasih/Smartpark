package ma.emsi.smartpark.auth.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import ma.emsi.smartpark.auth.model.AuditLog;

/** Écriture dans le journal d'audit. */
@ApplicationScoped
public class AuditLogRepository {

    @PersistenceContext(unitName = "smartparkPU")
    private EntityManager em;

    public void add(AuditLog entry) {
        em.persist(entry);
    }
}
