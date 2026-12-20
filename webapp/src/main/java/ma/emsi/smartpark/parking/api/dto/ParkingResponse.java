package ma.emsi.smartpark.parking.api.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import ma.emsi.smartpark.contract.dto.OccupancySnapshot;
import ma.emsi.smartpark.parking.model.Parking;
import ma.emsi.smartpark.parking.service.OpeningHours;

/** Parking renvoyé par l'API (DTO distinct de l'entité). */
public record ParkingResponse(
        long id,
        String name,
        String address,
        BigDecimal latitude,
        BigDecimal longitude,
        Map<String, List<String>> openingHours,
        boolean active,
        int capacity,
        int freeSpots,
        int reservedSpots,
        int occupiedSpots,
        int unavailableSpots,
        LocalDateTime createdAt,
        int version) {

    public static ParkingResponse of(Parking p, OccupancySnapshot c) {
        return new ParkingResponse(p.getId(), p.getName(), p.getAddress(), p.getLatitude(), p.getLongitude(),
                OpeningHours.fromJson(p.getOpeningHours()), p.isActive(), c.capacity(), c.free(), c.reserved(),
                c.occupied(), c.unavailable(), p.getCreatedAt(), p.getVersion());
    }
}
