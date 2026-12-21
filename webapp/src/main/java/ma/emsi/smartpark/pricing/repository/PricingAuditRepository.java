package ma.emsi.smartpark.pricing.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/**
 * Trace des changements tarifaires dans audit_log (exigence de sécurité du cahier des charges :
 * « AuditLog (… changements tarifaires) »). Insertion SQL seule, sans classe d'un autre module ;
 * la table est append-only (déclencheurs) et l'écriture suit la transaction de l'appelant.
 */
@ApplicationScoped
public class PricingAuditRepository {

    private static final int MAX_DETAILS = 500;

    @PersistenceContext(unitName = "smartparkPU")
    private EntityManager em;

    public void record(Long userId, String action, String details) {
        String text = details == null ? null
                : details.length() > MAX_DETAILS ? details.substring(0, MAX_DETAILS) : details;
        em.createNativeQuery("INSERT INTO audit_log (user_id, action, result, details) VALUES (?, ?, 'SUCCESS', ?)")
                .setParameter(1, userId)
                .setParameter(2, action)
                .setParameter(3, text)
                .executeUpdate();
    }
}
