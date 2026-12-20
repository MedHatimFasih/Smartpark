package ma.emsi.smartpark.contract.dto;

import java.math.BigDecimal;

/** Devis pour un créneau ; le prix est garanti à la réservation. */
public record Quote(
        long pricingRuleId,
        BigDecimal hourlyRate,
        BigDecimal total) {
}
