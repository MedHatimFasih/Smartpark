package ma.emsi.smartpark.pricing.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.pricing.model.PricingRule;

/**
 * Formule du cahier des charges, sans dépendance au serveur (testée par JUnit) :
 * Prix = Tbase × heures × kocc × khoraire × kjour × (1 - réduction), BigDecimal, arrondi au centime à la fin.
 * Pénalité de dépassement = Tbase × 0,25 h × tranches de 15 min entamées × kretard, sans coefficient dynamique.
 */
public final class PriceCalculator {

    private static final BigDecimal SIXTY = BigDecimal.valueOf(60);
    private static final BigDecimal QUARTER_HOUR = new BigDecimal("0.25");
    private static final BigDecimal LONG_STAY_HOURS = BigDecimal.valueOf(6);

    private PriceCalculator() {
    }

    /** Détail d'un calcul, affiché par le simulateur de la page de tarification. */
    public record Breakdown(
            BigDecimal baseRate,
            BigDecimal hours,
            BigDecimal occupancyFactor,
            BigDecimal hourFactor,
            BigDecimal dayFactor,
            BigDecimal discountRate,
            BigDecimal total,
            BigDecimal hourlyRate) {
    }

    /**
     * @param occupancyRate      taux d'occupation du parking, entre 0 et 1
     * @param holiday            le jour de début est férié
     * @param subscriberDiscount remise de l'abonnement actif, ou null si le conducteur n'est pas abonné
     */
    public static Breakdown quote(PricingRule rule, SpotCategory category, LocalDateTime start, LocalDateTime end,
                                  BigDecimal occupancyRate, boolean holiday, BigDecimal subscriberDiscount) {
        if (start == null || end == null || !end.isAfter(start)) {
            throw new IllegalArgumentException("La fin du créneau doit suivre son début");
        }
        BigDecimal base = rule.rateFor(category);
        BigDecimal hours = BigDecimal.valueOf(Duration.between(start, end).toMinutes())
                .divide(SIXTY, 4, RoundingMode.HALF_UP);
        BigDecimal kOcc = occupancyFactor(rule, occupancyRate);
        BigDecimal kHour = hourFactor(rule, start.toLocalTime());
        BigDecimal kDay = holiday || start.getDayOfWeek() == DayOfWeek.SUNDAY ? rule.getCoefSundayHoliday() : BigDecimal.ONE;

        BigDecimal discount = BigDecimal.ZERO;
        if (subscriberDiscount != null) {
            discount = discount.add(subscriberDiscount);
        }
        if (hours.compareTo(LONG_STAY_HOURS) > 0) {
            discount = discount.add(rule.getDiscountLongStay());
        }
        discount = discount.min(rule.getDiscountMax());

        BigDecimal total = base.multiply(hours).multiply(kOcc).multiply(kHour).multiply(kDay)
                .multiply(BigDecimal.ONE.subtract(discount))
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal hourly = total.divide(hours, 2, RoundingMode.HALF_UP);
        return new Breakdown(base, hours, kOcc, kHour, kDay, discount, total, hourly);
    }

    /** < 50 % : bas ; 50-79 % : normal ; 80-94 % : élevé ; 95 % et plus : complet. */
    public static BigDecimal occupancyFactor(PricingRule rule, BigDecimal rate) {
        BigDecimal r = rate == null ? BigDecimal.ZERO : rate;
        if (r.compareTo(new BigDecimal("0.50")) < 0) {
            return rule.getCoefOccupancyLow();
        }
        if (r.compareTo(new BigDecimal("0.80")) < 0) {
            return rule.getCoefOccupancyNormal();
        }
        if (r.compareTo(new BigDecimal("0.95")) < 0) {
            return rule.getCoefOccupancyHigh();
        }
        return rule.getCoefOccupancyFull();
    }

    /** D'après l'heure de début : creuse 22:00-06:59, pointe 08:00-09:59 et 17:00-18:59, sinon 1. */
    public static BigDecimal hourFactor(PricingRule rule, LocalTime start) {
        int h = start.getHour();
        if (h >= 22 || h < 7) {
            return rule.getCoefOffPeak();
        }
        if ((h >= 8 && h < 10) || (h >= 17 && h < 19)) {
            return rule.getCoefPeak();
        }
        return BigDecimal.ONE;
    }

    /** Dépassement : chaque tranche de 15 min entamée compte (20 min → 2 tranches → 0,5 h). */
    public static BigDecimal latePenalty(PricingRule rule, SpotCategory category, long lateMinutes) {
        if (lateMinutes <= 0) {
            return BigDecimal.ZERO.setScale(2);
        }
        long slices = (lateMinutes + 14) / 15;
        return rule.rateFor(category).multiply(QUARTER_HOUR).multiply(BigDecimal.valueOf(slices))
                .multiply(rule.getLatePenaltyFactor()).setScale(2, RoundingMode.HALF_UP);
    }
}
