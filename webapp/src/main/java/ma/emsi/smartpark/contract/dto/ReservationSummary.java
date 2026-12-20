package ma.emsi.smartpark.contract.dto;

import ma.emsi.smartpark.common.enums.ReservationStatus;
import java.time.LocalDateTime;

/** Réservation vue par les autres modules. */
public record ReservationSummary(
        long id,
        long userId,
        long spotId,
        LocalDateTime start,
        LocalDateTime end,
        ReservationStatus status) {
}
