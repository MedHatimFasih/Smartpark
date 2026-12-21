package ma.emsi.smartpark.pricing.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.contract.ParkingStructureService;
import ma.emsi.smartpark.contract.PricingService;
import ma.emsi.smartpark.contract.SubscriptionQueryService;
import ma.emsi.smartpark.contract.dto.OccupancySnapshot;
import ma.emsi.smartpark.contract.dto.Quote;
import ma.emsi.smartpark.pricing.model.PricingRule;
import ma.emsi.smartpark.pricing.repository.HolidayRepository;
import ma.emsi.smartpark.pricing.repository.PricingRuleRepository;

/**
 * Implémentation du contrat PricingService (utilisé par M5 et M7).
 * Le devis renvoie l'identifiant de la règle : M5 la mémorise, le prix reste garanti même si la règle change.
 */
@ApplicationScoped
@Transactional(Transactional.TxType.SUPPORTS)
public class PricingServiceImpl implements PricingService {

    @Inject
    private PricingRuleRepository rules;

    @Inject
    private HolidayRepository holidays;

    @Inject
    private ParkingStructureService structure;

    @Inject
    private SubscriptionQueryService subscriptions;

    @Override
    public Quote quote(long parkingId, SpotCategory category, LocalDateTime start, LocalDateTime end, long driverId) {
        PriceCalculator.Breakdown b = breakdown(parkingId, category, start, end, null, driverId, null);
        return new Quote(applicableRule(parkingId, start).getId(), b.hourlyRate(), b.total());
    }

    @Override
    public BigDecimal latePenalty(long pricingRuleId, SpotCategory category, long lateMinutes) {
        if (category == null) {
            throw new BusinessException(400, "VALIDATION_ERROR", "Catégorie obligatoire");
        }
        return PriceCalculator.latePenalty(rule(pricingRuleId), category, lateMinutes);
    }

    @Override
    public BigDecimal noShowPenalty(long pricingRuleId) {
        return rule(pricingRuleId).getNoShowPenalty();
    }

    /**
     * Calcul détaillé. occupancyOverride (0..1) et subscriberOverride servent au simulateur ;
     * null = occupation actuelle du parking et abonnement réel du conducteur.
     */
    public PriceCalculator.Breakdown breakdown(long parkingId, SpotCategory category, LocalDateTime start, LocalDateTime end,
                                               BigDecimal occupancyOverride, Long driverId, Boolean subscriberOverride) {
        if (category == null || start == null || end == null) {
            throw new BusinessException(400, "VALIDATION_ERROR", "Catégorie, début et fin obligatoires");
        }
        if (!end.isAfter(start.plusSeconds(59))) {
            throw new BusinessException(400, "VALIDATION_ERROR", "La fin du créneau doit suivre son début");
        }
        PricingRule rule = applicableRule(parkingId, start);
        BigDecimal occupancy = occupancyOverride != null ? occupancyOverride
                : structure.occupancy(parkingId).map(OccupancySnapshot::rate).orElse(BigDecimal.ZERO);
        BigDecimal subscriber = null;
        if (subscriberOverride != null) {
            subscriber = subscriberOverride ? rule.getDiscountSubscriber() : null;
        } else if (driverId != null) {
            // Le taux vient de la règle (paramètre daté et modifiable) ; M8 dit seulement si le conducteur est abonné.
            subscriber = subscriptions.activeDiscount(driverId, start.toLocalDate()).isPresent()
                    ? rule.getDiscountSubscriber() : null;
        }
        return PriceCalculator.quote(rule, category, start, end, occupancy, holidays.isHoliday(start.toLocalDate()), subscriber);
    }

    /** 404 si le parking n'existe pas : sans ce contrôle la règle globale donnerait un prix quand même. */
    public void requireParking(long parkingId) {
        if (structure.occupancy(parkingId).isEmpty()) {
            throw BusinessException.notFound("Parking introuvable");
        }
    }

    /** Règle du parking valable au début du créneau, sinon règle globale. */
    public PricingRule applicableRule(long parkingId, LocalDateTime at) {
        return rules.findValidAt(parkingId, at)
                .or(() -> rules.findValidAt(null, at))
                .orElseThrow(() -> new BusinessException(409, "NO_PRICING_RULE", "Aucune règle tarifaire valable à cette date"));
    }

    private PricingRule rule(long id) {
        return rules.findById(id).orElseThrow(() -> BusinessException.notFound("Règle tarifaire introuvable"));
    }
}
