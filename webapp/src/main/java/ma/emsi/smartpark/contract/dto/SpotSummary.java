package ma.emsi.smartpark.contract.dto;

import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.enums.SpotStatus;

/** Place vue par les autres modules. walkingMeters : marche depuis l'entrée (critère m du score, M5). */
public record SpotSummary(
        long id,
        long parkingId,
        long zoneId,
        String number,
        SpotCategory category,
        SpotStatus status,
        int walkingMeters,
        boolean active) {
}
