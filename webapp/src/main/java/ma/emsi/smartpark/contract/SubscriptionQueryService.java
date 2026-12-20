package ma.emsi.smartpark.contract;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

/**
 * Abonnements des conducteurs.
 * Fourni par M8 (Idriss), utilisé par M6 (réduction abonné).
 */
public interface SubscriptionQueryService {

    /** Remise (0,15 = 15 %) de l'abonnement actif du conducteur ce jour-là, vide s'il n'est pas abonné. */
    Optional<BigDecimal> activeDiscount(long userId, LocalDate day);
}
