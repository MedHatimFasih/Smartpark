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

    /**
     * Devis pour un créneau : règle du parking valable au début, sinon règle globale.
     * Le Quote porte l'identifiant de la règle, que la réservation mémorise (prix garanti).
     */
    Quote quote(long parkingId, SpotCategory category, LocalDateTime start, LocalDateTime end, long driverId);

    /** Pénalité de dépassement d'après la règle mémorisée : tarif horaire × kretard (1,5) par tranche de 15 min entamée. */
    BigDecimal latePenalty(long pricingRuleId, SpotCategory category, long lateMinutes);

    /** Pénalité de non-présentation de la règle mémorisée par la réservation (10 DH par défaut). */
    BigDecimal noShowPenalty(long pricingRuleId);
}
