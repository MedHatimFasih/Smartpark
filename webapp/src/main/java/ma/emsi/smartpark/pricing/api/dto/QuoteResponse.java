package ma.emsi.smartpark.pricing.api.dto;

import java.math.BigDecimal;
import ma.emsi.smartpark.pricing.service.PriceCalculator;

/** Devis détaillé renvoyé par GET /api/pricing/quote. */
public record QuoteResponse(long pricingRuleId, BigDecimal baseRate, BigDecimal hours, BigDecimal occupancyFactor,
                            BigDecimal hourFactor, BigDecimal dayFactor, BigDecimal discountRate, BigDecimal hourlyRate,
                            BigDecimal total) {

    public static QuoteResponse of(long ruleId, PriceCalculator.Breakdown b) {
        return new QuoteResponse(ruleId, b.baseRate(), b.hours(), b.occupancyFactor(), b.hourFactor(), b.dayFactor(),
                b.discountRate(), b.hourlyRate(), b.total());
    }
}
