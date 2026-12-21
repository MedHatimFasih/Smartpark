package ma.emsi.smartpark.pricing.service.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Nouvelle version d'une règle tarifaire. Bornes identiques aux contraintes CHECK de MySQL. */
public record RuleRequest(
        @Size(max = 120) String label,
        @NotNull LocalDateTime validFrom,
        @NotNull @DecimalMin("0.01") @Digits(integer = 8, fraction = 2) BigDecimal rateStandard,
        @NotNull @DecimalMin("0.01") @Digits(integer = 8, fraction = 2) BigDecimal ratePmr,
        @NotNull @DecimalMin("0.01") @Digits(integer = 8, fraction = 2) BigDecimal rateElectrique,
        @NotNull @DecimalMin("0.01") @Digits(integer = 8, fraction = 2) BigDecimal rateMoto,
        @NotNull @DecimalMin("0.01") @DecimalMax("9.99") @Digits(integer = 1, fraction = 2) BigDecimal coefOccupancyLow,
        @NotNull @DecimalMin("0.01") @DecimalMax("9.99") @Digits(integer = 1, fraction = 2) BigDecimal coefOccupancyNormal,
        @NotNull @DecimalMin("0.01") @DecimalMax("9.99") @Digits(integer = 1, fraction = 2) BigDecimal coefOccupancyHigh,
        @NotNull @DecimalMin("0.01") @DecimalMax("9.99") @Digits(integer = 1, fraction = 2) BigDecimal coefOccupancyFull,
        @NotNull @DecimalMin("0.01") @DecimalMax("9.99") @Digits(integer = 1, fraction = 2) BigDecimal coefOffPeak,
        @NotNull @DecimalMin("0.01") @DecimalMax("9.99") @Digits(integer = 1, fraction = 2) BigDecimal coefPeak,
        @NotNull @DecimalMin("0.01") @DecimalMax("9.99") @Digits(integer = 1, fraction = 2) BigDecimal coefSundayHoliday,
        @NotNull @DecimalMin("0") @DecimalMax("1") @Digits(integer = 1, fraction = 2) BigDecimal discountSubscriber,
        @NotNull @DecimalMin("0") @DecimalMax("1") @Digits(integer = 1, fraction = 2) BigDecimal discountLongStay,
        @NotNull @DecimalMin("0") @DecimalMax("1") @Digits(integer = 1, fraction = 2) BigDecimal discountMax,
        @NotNull @DecimalMin("1") @DecimalMax("9.99") @Digits(integer = 1, fraction = 2) BigDecimal latePenaltyFactor,
        @NotNull @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal noShowPenalty) {
}
