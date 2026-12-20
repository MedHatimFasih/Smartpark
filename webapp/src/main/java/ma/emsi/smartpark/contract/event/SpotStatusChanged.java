package ma.emsi.smartpark.contract.event;

import java.time.Instant;
import ma.emsi.smartpark.common.enums.SpotStatus;
import ma.emsi.smartpark.common.enums.StatusSource;

/**
 * Événement CDI émis par M3 après chaque changement d'état d'une place.
 * Observé par M4 (diffusion WebSocket) et par qui en a besoin, sans dépendre de M3.
 */
public record SpotStatusChanged(
        long spotId,
        long parkingId,
        SpotStatus oldStatus,
        SpotStatus newStatus,
        StatusSource source,
        Instant at) {
}
