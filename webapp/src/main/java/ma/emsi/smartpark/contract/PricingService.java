package ma.emsi.smartpark.contract;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.contract.dto.Quote;

/**
 * Calcul des prix.
 * Fourni par M6 (Idriss), utilisé par M5, M7.
 */
public interface PricingService {

    /** Devis pour un créneau. */
    Quote quote(long parkingId, SpotCategory category, LocalDateTime start, LocalDateTime end, long driverId);

    /** Pénalité de dépassement, par tranche de 15 min entamée. */
    BigDecimal latePenalty(long pricingRuleId, SpotCategory category, long lateMinutes);
}
