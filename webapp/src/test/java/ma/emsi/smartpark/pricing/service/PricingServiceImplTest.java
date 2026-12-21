package ma.emsi.smartpark.pricing.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.common.model.BaseEntity;
import ma.emsi.smartpark.contract.ParkingStructureService;
import ma.emsi.smartpark.contract.SubscriptionQueryService;
import ma.emsi.smartpark.contract.dto.Quote;
import ma.emsi.smartpark.pricing.model.PricingRule;
import ma.emsi.smartpark.pricing.repository.HolidayRepository;
import ma.emsi.smartpark.pricing.repository.PricingRuleRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Contrat PricingService : choix de la règle, remise abonné, prix garanti (scénario T7). */
@ExtendWith(MockitoExtension.class)
class PricingServiceImplTest {

    private static final LocalDateTime TUESDAY_1730 = LocalDateTime.of(2026, 12, 22, 17, 30);

    @Mock
    private PricingRuleRepository rules;
    @Mock
    private HolidayRepository holidays;
    @Mock
    private ParkingStructureService structure;
    @Mock
    private SubscriptionQueryService subscriptions;

    @InjectMocks
    private PricingServiceImpl service;

    @Test
    void parkingWithoutOwnRuleFallsBackOnGlobalRule() {
        PricingRule global = rule(1L, new BigDecimal("8.00"));
        when(rules.findValidAt(eq(5L), any())).thenReturn(Optional.empty());
        when(rules.findValidAt(isNull(), any())).thenReturn(Optional.of(global));

        Quote q = service.quote(5L, SpotCategory.STANDARD, TUESDAY_1730, TUESDAY_1730.plusHours(1), 9L);

        assertEquals(1L, q.pricingRuleId());
    }

    @Test
    void noRuleAtAllIsAConflict() {
        when(rules.findValidAt(any(), any())).thenReturn(Optional.empty());
        BusinessException e = assertThrows(BusinessException.class,
                () -> service.quote(5L, SpotCategory.STANDARD, TUESDAY_1730, TUESDAY_1730.plusHours(1), 9L));
        assertEquals(409, e.getHttpStatus());
    }

    /** Le taux abonné vient de la règle (paramètre daté), pas du plan de l'abonnement. */
    @Test
    void subscriberDiscountComesFromTheRule() {
        PricingRule r = rule(1L, new BigDecimal("8.00"));
        when(rules.findValidAt(eq(5L), any())).thenReturn(Optional.of(r));
        when(subscriptions.activeDiscount(anyLong(), any())).thenReturn(Optional.of(new BigDecimal("0.40")));

        PriceCalculator.Breakdown b = service.breakdown(5L, SpotCategory.STANDARD, TUESDAY_1730,
                TUESDAY_1730.plusHours(3), new BigDecimal("0.85"), 9L, null);

        assertEquals(new BigDecimal("30.60"), b.total());
    }

    /** T7 : la pénalité d'une réservation confirmée se calcule avec la règle mémorisée, même si une version plus chère existe. */
    @Test
    void penaltiesUseTheMemorisedRule() {
        PricingRule old = rule(1L, new BigDecimal("8.00"));
        when(rules.findById(1L)).thenReturn(Optional.of(old));

        assertEquals(new BigDecimal("6.00"), service.latePenalty(1L, SpotCategory.STANDARD, 20));
        assertEquals(new BigDecimal("10.00"), service.noShowPenalty(1L));
    }

    @Test
    void endBeforeStartIsRejected() {
        BusinessException e = assertThrows(BusinessException.class,
                () -> service.quote(5L, SpotCategory.STANDARD, TUESDAY_1730, TUESDAY_1730, 9L));
        assertEquals(400, e.getHttpStatus());
    }

    private static PricingRule rule(long id, BigDecimal standard) {
        PricingRule r = new PricingRule();
        r.setRates(standard, standard, new BigDecimal("12.00"), new BigDecimal("4.00"));
        try {
            Field f = BaseEntity.class.getDeclaredField("id");
            f.setAccessible(true);
            f.set(r, id);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return r;
    }
}
