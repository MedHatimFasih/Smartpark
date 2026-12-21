package ma.emsi.smartpark.common.persistence;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import ma.emsi.smartpark.common.error.BusinessException;

/**
 * Clés d'idempotence (en-tête Idempotency-Key) : une même demande envoyée deux fois n'est traitée qu'une fois.
 * À appeler dans la transaction de l'opération : si elle échoue, la clé est rendue.
 */
@ApplicationScoped
public class IdempotencyKeys {

    @PersistenceContext(unitName = "smartparkPU")
    private EntityManager em;

    /** Clé sans espaces autour, ou 400 si elle manque ou dépasse 80 caractères. */
    public static String require(String key) {
        String clean = key == null ? "" : key.strip();
        if (clean.isEmpty() || clean.length() > 80) {
            throw new BusinessException(400, "VALIDATION", "Clé d'idempotence obligatoire (80 caractères au plus)");
        }
        return clean;
    }

    /** Prend la clé pour cette opération. Faux si elle existe déjà (même une demande encore en cours : on attend sa fin). */
    public boolean claim(long userId, String operation, String key, LocalDateTime now) {
        return em.createNativeQuery("INSERT IGNORE INTO idempotency_key (user_id, key_value, operation, created_at) VALUES (?1, ?2, ?3, ?4)")
                .setParameter(1, userId).setParameter(2, key).setParameter(3, operation).setParameter(4, now)
                .executeUpdate() == 1;
    }

    /** Ce que la première demande a créé. FOR SHARE : FOR UPDATE causerait un interblocage entre plusieurs envois répétés. */
    public Optional<Long> resource(long userId, String operation, String key) {
        List<?> rows = em.createNativeQuery("SELECT resource_id FROM idempotency_key WHERE user_id = ?1 AND operation = ?2 AND key_value = ?3 FOR SHARE")
                .setParameter(1, userId).setParameter(2, operation).setParameter(3, key).getResultList();
        return rows.stream().filter(r -> r != null).map(r -> ((Number) r).longValue()).findFirst();
    }

    public void setResource(long userId, String operation, String key, long resourceId) {
        em.createNativeQuery("UPDATE idempotency_key SET resource_id = ?1 WHERE user_id = ?2 AND operation = ?3 AND key_value = ?4")
                .setParameter(1, resourceId).setParameter(2, userId).setParameter(3, operation).setParameter(4, key).executeUpdate();
    }
}
