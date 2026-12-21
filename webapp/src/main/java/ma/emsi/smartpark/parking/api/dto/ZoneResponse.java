package ma.emsi.smartpark.parking.api.dto;

import ma.emsi.smartpark.parking.model.ParkingZone;

/** Zone renvoyée par l'API. */
public record ZoneResponse(long id, long parkingId, String code, String label, int floor, int version) {

    public static ZoneResponse of(ParkingZone z) {
        return new ZoneResponse(z.getId(), z.getParking().getId(), z.getCode(), z.getLabel(), z.getFloor(), z.getVersion());
    }
}
