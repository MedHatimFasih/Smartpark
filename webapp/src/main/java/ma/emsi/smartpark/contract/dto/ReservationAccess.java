package ma.emsi.smartpark.contract.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import ma.emsi.smartpark.common.enums.ReservationStatus;
import ma.emsi.smartpark.common.enums.SpotCategory;

/** Réservation vue par le contrôle des accès (M7). category : celle de la place, qui fixe le tarif. Dates en UTC. */
public record ReservationAccess(
        long id,
        long spotId,
        String spotNumber,
        SpotCategory category,
        long parkingId,
        String parkingName,
        LocalDateTime start,
        LocalDateTime end,
        ReservationStatus status,
        BigDecimal guaranteedPrice,
        long pricingRuleId) {
}
