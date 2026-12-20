package ma.emsi.smartpark.pricing.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import ma.emsi.smartpark.common.persistence.EntityManagers;
import ma.emsi.smartpark.pricing.model.PricingRule;

/** Accès aux versions des règles tarifaires. parkingId null = règles globales. */
@ApplicationScoped
public class PricingRuleRepository {

    @PersistenceContext(unitName = "smartparkPU")
    private EntityManager em;

    public PricingRule save(PricingRule rule) {
        em.persist(rule);
        EntityManagers.flush(em);
        return rule;
    }

    public Optional<PricingRule> findById(long id) {
        return Optional.ofNullable(em.find(PricingRule.class, id));
    }

    /** Versions d'une portée, la plus récente d'abord. */
    public List<PricingRule> findVersions(Long parkingId) {
        return scoped("SELECT r FROM PricingRule r WHERE ", parkingId, " ORDER BY r.version DESC").getResultList();
    }

    /** Version valable à cet instant pour cette portée (pas de repli sur la règle globale). */
    public Optional<PricingRule> findValidAt(Long parkingId, LocalDateTime at) {
        return scoped("SELECT r FROM PricingRule r WHERE ", parkingId,
                        " AND r.validFrom <= :at AND (r.validTo IS NULL OR r.validTo > :at) ORDER BY r.version DESC")
                .setParameter("at", at)
                .setMaxResults(1)
                .getResultList().stream().findFirst();
    }

    /** Dernière version de la portée, verrouillée : deux créations simultanées ne prennent pas le même numéro. */
    public Optional<PricingRule> findLatestForUpdate(Long parkingId) {
        return scoped("SELECT r FROM PricingRule r WHERE ", parkingId, " ORDER BY r.version DESC")
                .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .setMaxResults(1)
                .getResultList().stream().findFirst();
    }

    private TypedQuery<PricingRule> scoped(String start, Long parkingId, String end) {
        TypedQuery<PricingRule> query = em.createQuery(start
                + (parkingId == null ? "r.parkingId IS NULL" : "r.parkingId = :parking") + end, PricingRule.class);
        if (parkingId != null) {
            query.setParameter("parking", parkingId);
        }
        return query;
    }
}
