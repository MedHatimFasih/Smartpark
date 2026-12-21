package ma.emsi.smartpark.pricing.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import ma.emsi.smartpark.common.api.UserRef;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.common.persistence.EntityManagers;
import ma.emsi.smartpark.common.security.AccessGuard;
import ma.emsi.smartpark.common.validation.RequestValidator;
import ma.emsi.smartpark.pricing.model.Holiday;
import ma.emsi.smartpark.pricing.model.PricingRule;
import ma.emsi.smartpark.pricing.repository.HolidayRepository;
import ma.emsi.smartpark.pricing.repository.PricingAuditRepository;
import ma.emsi.smartpark.pricing.repository.PricingRuleRepository;
import ma.emsi.smartpark.pricing.service.dto.HolidayRequest;
import ma.emsi.smartpark.pricing.service.dto.RuleRequest;

/**
 * Administration de la tarification (M6) : versions des règles et jours fériés.
 * Règle globale : administrateur. Règle d'un parking : administrateur ou gestionnaire du parking.
 * Une version n'est jamais modifiée : on en crée une nouvelle, qui clôt la précédente.
 * Jours fériés : administrateur.
 */
@ApplicationScoped
@Transactional
public class PricingAdminService {

    @Inject
    private PricingRuleRepository rules;

    @Inject
    private HolidayRepository holidays;

    @Inject
    private PricingServiceImpl pricing;

    @Inject
    private PricingAuditRepository audit;

    @Inject
    private AccessGuard guard;

    @Inject
    private RequestValidator validator;

    @PersistenceContext(unitName = "smartparkPU")
    private EntityManager em;

    /** Versions d'une portée (parkingId null = globale), la plus récente d'abord. */
    @Transactional(Transactional.TxType.SUPPORTS)
    public List<PricingRule> versions(Long parkingId) {
        requireReader(parkingId);
        return rules.findVersions(parkingId);
    }

    /** Version en vigueur maintenant pour la portée (sans repli sur la globale), ou vide. */
    @Transactional(Transactional.TxType.SUPPORTS)
    public Optional<PricingRule> current(Long parkingId) {
        requireReader(parkingId);
        return rules.findValidAt(parkingId, EntityManagers.nowUtc());
    }

    /** Nouvelle version, au plus tôt maintenant, après la dernière version de la portée. */
    public PricingRule createVersion(Long parkingId, RuleRequest request) {
        requireWriter(parkingId);
        validator.validate(request);
        LocalDateTime now = EntityManagers.nowUtc().withSecond(0).withNano(0);
        if (request.validFrom().isBefore(now)) {
            throw new BusinessException(400, "VALIDATION_ERROR", "Une nouvelle version ne peut pas commencer dans le passé");
        }
        Optional<PricingRule> latest = rules.findLatestForUpdate(parkingId);
        if (latest.isPresent() && !request.validFrom().isAfter(latest.get().getValidFrom())) {
            throw BusinessException.conflict("PRICING_VERSION_ORDER",
                    "La nouvelle version doit commencer après la version " + latest.get().getVersion());
        }
        latest.filter(r -> r.getValidTo() == null || r.getValidTo().isAfter(request.validFrom()))
                .ifPresent(r -> r.endAt(request.validFrom()));
        PricingRule rule = new PricingRule();
        rule.identify(parkingId, latest.map(r -> r.getVersion() + 1).orElse(1),
                request.label() == null || request.label().isBlank() ? null : request.label().trim(),
                request.validFrom(), guard.currentUserId());
        rule.setRates(request.rateStandard(), request.ratePmr(), request.rateElectrique(), request.rateMoto());
        rule.setOccupancyFactors(request.coefOccupancyLow(), request.coefOccupancyNormal(), request.coefOccupancyHigh(),
                request.coefOccupancyFull());
        rule.setTimeFactors(request.coefOffPeak(), request.coefPeak(), request.coefSundayHoliday());
        rule.setDiscountsAndPenalties(request.discountSubscriber(), request.discountLongStay(), request.discountMax(),
                request.latePenaltyFactor(), request.noShowPenalty());
        PricingRule saved = rules.save(rule);
        audit.record(guard.currentUserId(), "PRICING_RULE_CREATED",
                (parkingId == null ? "Règle globale" : "Parking " + parkingId) + " · version " + saved.getVersion()
                        + " · id " + saved.getId() + " · valable dès " + saved.getValidFrom());
        return saved;
    }

    /** Simulation pour la page : occupation et abonnement choisis par le gestionnaire. */
    @Transactional(Transactional.TxType.SUPPORTS)
    public PriceCalculator.Breakdown simulate(Long parkingId, SpotCategory category, LocalDateTime start, LocalDateTime end,
                                              int occupancyPercent, boolean subscriber) {
        requireReader(parkingId);
        if (occupancyPercent < 0 || occupancyPercent > 100) {
            throw new BusinessException(400, "VALIDATION_ERROR", "Occupation entre 0 et 100 %");
        }
        // parkingId null : règle globale (aucun parking n'a l'identifiant 0, d'où le repli sur la globale).
        return pricing.breakdown(parkingId == null ? 0L : parkingId, category, start, end,
                BigDecimal.valueOf(occupancyPercent).movePointLeft(2),
                null, subscriber);
    }

    @Transactional(Transactional.TxType.SUPPORTS)
    public List<Holiday> holidays(LocalDate from) {
        guard.requireRole(RoleName.ADMIN, RoleName.MANAGER);
        return holidays.findFrom(from == null ? LocalDate.now().withDayOfYear(1) : from);
    }

    public Holiday addHoliday(HolidayRequest request) {
        guard.requireRole(RoleName.ADMIN);
        validator.validate(request);
        if (holidays.isHoliday(request.day())) {
            throw BusinessException.conflict("HOLIDAY_EXISTS", "Ce jour est déjà férié");
        }
        Holiday saved = holidays.save(new Holiday(request.day(), request.label().trim(), guard.currentUserId()));
        audit.record(guard.currentUserId(), "HOLIDAY_ADDED", saved.getDay() + " · " + saved.getLabel());
        return saved;
    }

    public void deleteHoliday(long id) {
        guard.requireRole(RoleName.ADMIN);
        Holiday holiday = holidays.findById(id).orElseThrow(() -> BusinessException.notFound("Jour férié introuvable"));
        holidays.delete(holiday);
        audit.record(guard.currentUserId(), "HOLIDAY_DELETED", holiday.getDay() + " · " + holiday.getLabel());
    }

    /** Noms des auteurs des versions (lecture seule de la table user de M1, sans ses classes). */
    @Transactional(Transactional.TxType.SUPPORTS)
    public Map<Long, UserRef> users(Collection<Long> ids) {
        List<Long> clean = ids.stream().filter(Objects::nonNull).distinct().toList();
        if (clean.isEmpty()) {
            return new HashMap<>(); // pas Map.of() : get(null) y lève une erreur (auteur null = système)
        }
        List<?> rows = em.createNativeQuery("SELECT id, full_name, email FROM user WHERE id IN ("
                + clean.stream().map(String::valueOf).collect(Collectors.joining(",")) + ")").getResultList();
        return rows.stream().map(r -> UserRef.fromRow((Object[]) r))
                .collect(Collectors.toMap(UserRef::getId, Function.identity()));
    }

    /** Lecture : administrateur ; gestionnaire pour la règle globale et ses parkings. */
    private void requireReader(Long parkingId) {
        guard.requireRole(RoleName.ADMIN, RoleName.MANAGER);
        if (parkingId != null) {
            guard.requireParkingAccess(parkingId);
        }
    }

    private void requireWriter(Long parkingId) {
        if (parkingId == null) {
            guard.requireRole(RoleName.ADMIN);
        } else {
            guard.requireRole(RoleName.ADMIN, RoleName.MANAGER);
            guard.requireParkingAccess(parkingId);
        }
    }
}
