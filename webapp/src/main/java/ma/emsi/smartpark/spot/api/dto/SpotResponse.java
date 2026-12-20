package ma.emsi.smartpark.spot.api.dto;

import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.enums.SpotStatus;
import ma.emsi.smartpark.spot.model.Spot;

/** Place renvoyée par l'API. */
public record SpotResponse(long id, long zoneId, String number, SpotCategory category, SpotStatus status,
                           int walkingMeters, int version) {

    public static SpotResponse of(Spot s) {
        return new SpotResponse(s.getId(), s.getZoneId(), s.getNumber(), s.getCategory(), s.getStatus(),
                s.getWalkingMeters(), s.getVersion());
    }
}
