package ma.emsi.smartpark.contract.dto;

import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.enums.SpotStatus;

/** Place vue par les autres modules. walkingMeters : marche depuis l'entrée, pénalité d'étage comprise (critère m du score). */
public record SpotSummary(
        long id,
        long parkingId,
        String number,
        SpotCategory category,
        int floor,
        int walkingMeters,
        SpotStatus status) {
}
