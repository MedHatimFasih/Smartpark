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

    /** Durée > 6 h : −10 % ; exactement 6 h : pas de réduction longue durée. */
    @Test
    void longStayDiscountOnlyAboveSixHours() {
        LocalDateTime tuesday = LocalDateTime.of(2026, 12, 22, 11, 0);
        PriceCalculator.Breakdown six = PriceCalculator.quote(rule, SpotCategory.STANDARD, tuesday, tuesday.plusHours(6),
                new BigDecimal("0.60"), false, null);
        assertEquals(0, six.discountRate().signum());
        assertEquals(new BigDecimal("48.00"), six.total());
        PriceCalculator.Breakdown seven = PriceCalculator.quote(rule, SpotCategory.STANDARD, tuesday, tuesday.plusHours(7),
                new BigDecimal("0.60"), false, null);
        assertEquals(new BigDecimal("50.40"), seven.total());
    }

    /** Abonné (15 %) + longue durée (10 %) = 25 %, le plafond. */
    @Test
    void subscriberAndLongStayAreCappedAt25Percent() {
        LocalDateTime tuesday = LocalDateTime.of(2026, 12, 22, 11, 0);
        PriceCalculator.Breakdown b = PriceCalculator.quote(rule, SpotCategory.STANDARD, tuesday, tuesday.plusHours(8),
                new BigDecimal("0.60"), false, rule.getDiscountSubscriber());
        assertEquals(0, b.discountRate().compareTo(new BigDecimal("0.25")));
        assertEquals(new BigDecimal("48.00"), b.total());
    }

    /** Jour férié saisi par l'administrateur : même coefficient que le dimanche. */
    @Test
    void holidayUsesSundayHolidayFactor() {
        LocalDateTime friday = LocalDateTime.of(2027, 1, 1, 11, 0);
        PriceCalculator.Breakdown b = PriceCalculator.quote(rule, SpotCategory.MOTO, friday, friday.plusHours(2),
                new BigDecimal("0.60"), true, null);
        assertEquals(new BigDecimal("7.20"), b.total());
    }

    /** Bornes horaires : 06:59 creuse, 07:00 normale, 09:59 pointe, 10:00 normale, 22:00 creuse. */
    @Test
    void hourBandBoundaries() {
        assertEquals(rule.getCoefOffPeak(), PriceCalculator.hourFactor(rule, LocalTime.of(6, 59)));
        assertEquals(BigDecimal.ONE, PriceCalculator.hourFactor(rule, LocalTime.of(7, 0)));
        assertEquals(rule.getCoefPeak(), PriceCalculator.hourFactor(rule, LocalTime.of(9, 59)));
        assertEquals(BigDecimal.ONE, PriceCalculator.hourFactor(rule, LocalTime.of(10, 0)));
        assertEquals(rule.getCoefPeak(), PriceCalculator.hourFactor(rule, LocalTime.of(17, 0)));
        assertEquals(BigDecimal.ONE, PriceCalculator.hourFactor(rule, LocalTime.of(19, 0)));
        assertEquals(rule.getCoefOffPeak(), PriceCalculator.hourFactor(rule, LocalTime.of(22, 0)));
    }

    /** Durée exacte en minutes : 20 min de place ÉLECTRIQUE à 12 DH/h, sans coefficient = 4,00 DH. */
    @Test
    void shortSlotUsesExactMinutes() {
        LocalDateTime t = LocalDateTime.of(2026, 12, 22, 11, 0);
        PriceCalculator.Breakdown b = PriceCalculator.quote(rule, SpotCategory.ELECTRIQUE, t, t.plusMinutes(20),
                new BigDecimal("0.60"), false, null);
        assertEquals(new BigDecimal("4.00"), b.total());
        assertEquals(new BigDecimal("12.00"), b.hourlyRate());
    }
}
