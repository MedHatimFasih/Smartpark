package ma.emsi.smartpark.pricing.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.pricing.model.PricingRule;
import org.junit.jupiter.api.Test;

/** Formule de prix du cahier des charges, avec les coefficients par défaut de PricingRule. */
class PriceCalculatorTest {

    private final PricingRule rule = new PricingRule();

    /** Mardi 22/12/2026 17:30, 3 h, place STANDARD, occupation 85 %, conducteur abonné. */
    @Test
    void specExampleGives30_60() {
        LocalDateTime start = LocalDateTime.of(2026, 12, 22, 17, 30);
        PriceCalculator.Breakdown b = PriceCalculator.quote(rule, SpotCategory.STANDARD, start, start.plusHours(3),
                new BigDecimal("0.85"), false, new BigDecimal("0.15"));
        assertEquals(new BigDecimal("30.60"), b.total());
    }

    @Test
    void lateTwentyMinutesCountsTwoQuarterHours() {
        assertEquals(new BigDecimal("6.00"), PriceCalculator.latePenalty(rule, SpotCategory.STANDARD, 20));
        assertEquals(new BigDecimal("0.00"), PriceCalculator.latePenalty(rule, SpotCategory.STANDARD, 0));
    }

    @Test
    void occupancyBands() {
        assertEquals(rule.getCoefOccupancyLow(), PriceCalculator.occupancyFactor(rule, new BigDecimal("0.49")));
        assertEquals(rule.getCoefOccupancyNormal(), PriceCalculator.occupancyFactor(rule, new BigDecimal("0.50")));
        assertEquals(rule.getCoefOccupancyHigh(), PriceCalculator.occupancyFactor(rule, new BigDecimal("0.80")));
        assertEquals(rule.getCoefOccupancyFull(), PriceCalculator.occupancyFactor(rule, new BigDecimal("0.95")));
    }

    @Test
    void hourBands() {
        assertEquals(rule.getCoefOffPeak(), PriceCalculator.hourFactor(rule, LocalTime.of(23, 0)));
        assertEquals(rule.getCoefPeak(), PriceCalculator.hourFactor(rule, LocalTime.of(8, 15)));
        assertEquals(BigDecimal.ONE, PriceCalculator.hourFactor(rule, LocalTime.of(12, 0)));
    }

    @Test
    void sundayUsesSundayFactorAndDiscountIsCapped() {
        LocalDateTime sunday = LocalDateTime.of(2026, 12, 20, 12, 0);
        PriceCalculator.Breakdown b = PriceCalculator.quote(rule, SpotCategory.STANDARD, sunday, sunday.plusHours(8),
                new BigDecimal("0.30"), false, new BigDecimal("0.15"));
        assertEquals(rule.getCoefSundayHoliday(), b.dayFactor());
        assertEquals(0, b.discountRate().compareTo(rule.getDiscountMax().min(new BigDecimal("0.15").add(rule.getDiscountLongStay()))));
    }

    @Test
    void emptySlotIsRejected() {
        LocalDateTime t = LocalDateTime.of(2026, 12, 22, 10, 0);
        assertThrows(IllegalArgumentException.class,
                () -> PriceCalculator.quote(rule, SpotCategory.STANDARD, t, t, BigDecimal.ZERO, false, null));
    }
}
